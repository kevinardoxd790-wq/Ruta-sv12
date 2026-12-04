import com.graphhopper.GHRequest;
import com.graphhopper.GHResponse;
import com.graphhopper.GraphHopper;
import com.graphhopper.config.CHProfile;
import com.graphhopper.config.Profile;
import com.graphhopper.reader.ReaderElement;
import com.graphhopper.reader.ReaderNode;
import com.graphhopper.reader.ReaderWay;
import com.graphhopper.reader.osm.OSMInputFile;
import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.BufferedWriter;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStreamWriter;
import java.net.HttpURLConnection;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.text.Normalizer;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;
import java.util.zip.GZIPOutputStream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

public class GhGraphBuilder {
    private static final String MAPSFORGE_SV_URL =
        "https://download.mapsforge.org/maps/v5/central-america/el-salvador.map";
    private static final String GEOFABRIK_SV_PBF_URL =
        "https://download.geofabrik.de/central-america/el-salvador/el-salvador-latest.osm.pbf";

    private static final Pattern DIACRITICS_REGEX = Pattern.compile("\\p{InCombiningDiacriticalMarks}+");
    private static final Pattern NON_ALNUM_REGEX = Pattern.compile("[^a-z0-9]+");

    public static void main(String[] args) throws Exception {
        if (args.length < 2) {
            System.err.println("Usage: GhGraphBuilder <assetsDir> <tmpDir>");
            System.exit(1);
        }
        File assetsDir = new File(args[0]);
        File tmpDir = new File(args[1]);
        assetsDir.mkdirs();
        tmpDir.mkdirs();

        File mapFile = new File(assetsDir, "el-salvador.map");
        downloadIfMissing(MAPSFORGE_SV_URL, mapFile);

        File pbfFile = new File(tmpDir, "el-salvador-latest.osm.pbf");
        File ghZipFile = new File(assetsDir, "el-salvador-gh53.zip");
        File poisGzFile = new File(assetsDir, "el-salvador-pois.dat");

        boolean needGraph = !hasTurnCostsArchive(ghZipFile);
        boolean needPois = !poisGzFile.exists() || poisGzFile.length() < 50_000L;

        if (needGraph || needPois) {
            downloadIfMissing(GEOFABRIK_SV_PBF_URL, pbfFile);
        }

        if (needPois) {
            buildElSalvadorPoiIndex(pbfFile, poisGzFile);
        } else {
            System.out.println("Using cached " + poisGzFile.getName() + " (" + (poisGzFile.length() / 1024) + " KB)");
        }

        new File(assetsDir, "el-salvador-gh.zip").delete();
        if (needGraph) {
            File graphDir = new File(tmpDir, "el-salvador-gh");
            deleteRecursively(graphDir);
            graphDir.mkdirs();

            GraphHopper hopper = new GraphHopper();
            hopper.setOSMFile(pbfFile.getAbsolutePath());
            hopper.setGraphHopperLocation(graphDir.getAbsolutePath());
            hopper.setProfiles(
                new Profile("car")
                    .setVehicle("car")
                    .setWeighting("fastest")
                    .setTurnCosts(true)
                    .putHint("u_turn_costs", 120),
                new Profile("foot")
                    .setVehicle("foot")
                    .setWeighting("fastest")
            );
            hopper.getCHPreparationHandler().setCHProfiles(
                new CHProfile("car"),
                new CHProfile("foot")
            );
            hopper.importOrLoad();

            // Smoke test route: San Salvador (13.6929, -89.2182) -> Santa Ana (13.9942, -89.5597)
            GHResponse carTest = hopper.route(
                new GHRequest(13.6929, -89.2182, 13.9942, -89.5597).setProfile("car")
            );
            if (carTest.hasErrors()) {
                throw new RuntimeException("Car smoke test failed: " + carTest.getErrors());
            }
            System.out.println(
                "El Salvador GraphHopper (turn_costs=true) smoke test OK! San Salvador -> Santa Ana: "
                    + Math.round(carTest.getBest().getDistance() / 1000.0)
                    + " km"
            );
            hopper.close();

            new File(graphDir, ".sv_graph_tc2").createNewFile();
            zipDirectory(graphDir, ghZipFile);
            System.out.println("Created " + ghZipFile.getName() + " (" + (ghZipFile.length() / 1024) + " KB)");
        } else {
            System.out.println("Using cached " + ghZipFile.getName() + " (" + (ghZipFile.length() / 1024) + " KB)");
        }
    }

    private static final class PoiEntry {
        final String name;
        final String searchText;
        final String category;
        final String subtitle;
        final double lat;
        final double lon;
        final int rankPriority;

        PoiEntry(
            String name,
            String searchText,
            String category,
            String subtitle,
            double lat,
            double lon,
            int rankPriority
        ) {
            this.name = name;
            this.searchText = searchText;
            this.category = category;
            this.subtitle = subtitle;
            this.lat = lat;
            this.lon = lon;
            this.rankPriority = rankPriority;
        }
    }

    private static void buildElSalvadorPoiIndex(File pbfFile, File outGzFile) throws Exception {
        System.out.println("Extracting all El Salvador POIs, plazas & places from " + pbfFile.getName() + "...");
        int cap = 1_048_576;
        long[] nodeIds = new long[cap];
        long[] nodeCoords = new long[cap];
        int nodeCount = 0;
        long lastId = Long.MIN_VALUE;
        boolean monotonic = true;

        Map<String, PoiEntry> dedup = new HashMap<>(65_536);

        try (OSMInputFile osm = new OSMInputFile(pbfFile)) {
            osm.setWorkerThreads(2).open();
            ReaderElement elem;
            while ((elem = osm.getNext()) != null) {
                if (elem.isType(ReaderElement.NODE)) {
                    ReaderNode node = (ReaderNode) elem;
                    long id = node.getId();
                    double lat = node.getLat();
                    double lon = node.getLon();
                    if (nodeCount == nodeIds.length) {
                        int nextCap = nodeIds.length + (nodeIds.length >> 1);
                        nodeIds = Arrays.copyOf(nodeIds, nextCap);
                        nodeCoords = Arrays.copyOf(nodeCoords, nextCap);
                    }
                    if (id < lastId) monotonic = false;
                    lastId = id;
                    nodeIds[nodeCount] = id;
                    nodeCoords[nodeCount] = packCoord(lat, lon);
                    nodeCount++;

                    if (node.hasTags() && isInsideSvBounds(lat, lon)) {
                        addElementIfRelevant(node, lat, lon, false, dedup);
                    }
                } else if (elem.isType(ReaderElement.WAY)) {
                    if (!monotonic) {
                        sortParallelNodes(nodeIds, nodeCoords, nodeCount);
                        monotonic = true;
                    }
                    ReaderWay way = (ReaderWay) elem;
                    if (!way.hasTags()) continue;
                    var refs = way.getNodes();
                    if (refs == null || refs.isEmpty()) continue;

                    double sumLat = 0.0;
                    double sumLon = 0.0;
                    int hitCount = 0;
                    for (int i = 0; i < refs.size(); i++) {
                        int idx = Arrays.binarySearch(nodeIds, 0, nodeCount, refs.get(i));
                        if (idx >= 0) {
                            long packed = nodeCoords[idx];
                            sumLat += unpackLat(packed);
                            sumLon += unpackLon(packed);
                            hitCount++;
                        }
                    }
                    if (hitCount > 0) {
                        double avgLat = sumLat / hitCount;
                        double avgLon = sumLon / hitCount;
                        if (isInsideSvBounds(avgLat, avgLon)) {
                            addElementIfRelevant(way, avgLat, avgLon, true, dedup);
                        }
                    }
                }
            }
        }

        File part = new File(outGzFile.getAbsolutePath() + ".part");
        try (BufferedWriter writer = new BufferedWriter(
            new OutputStreamWriter(
                new GZIPOutputStream(new BufferedOutputStream(new FileOutputStream(part))),
                StandardCharsets.UTF_8
            )
        )) {
            for (PoiEntry e : dedup.values()) {
                writer.write(sanitizeTab(e.name));
                writer.write('\t');
                writer.write(sanitizeTab(e.searchText));
                writer.write('\t');
                writer.write(sanitizeTab(e.category));
                writer.write('\t');
                writer.write(sanitizeTab(e.subtitle));
                writer.write('\t');
                writer.write(String.format(Locale.US, "%.6f", e.lat));
                writer.write('\t');
                writer.write(String.format(Locale.US, "%.6f", e.lon));
                writer.write('\t');
                writer.write(Integer.toString(e.rankPriority));
                writer.write('\n');
            }
        }
        if (outGzFile.exists()) outGzFile.delete();
        if (!part.renameTo(outGzFile)) {
            throw new IOException("Could not rename " + part + " to " + outGzFile);
        }
        System.out.println(
            "Created " + outGzFile.getName() + " with " + dedup.size()
                + " places/streets (" + (outGzFile.length() / 1024) + " KB)"
        );
    }

    private static void addElementIfRelevant(
        ReaderElement elem,
        double lat,
        double lon,
        boolean isWay,
        Map<String, PoiEntry> dedup
    ) {
        String name = firstNonBlank(
            elem.getTag("name:es"),
            elem.getTag("name"),
            elem.getTag("addr:housename"),
            elem.getTag("brand")
        );
        if (name == null || name.length() < 2) return;

        String place = elem.getTag("place");
        String amenity = elem.getTag("amenity");
        String shop = elem.getTag("shop");
        String healthcare = elem.getTag("healthcare");
        String tourism = elem.getTag("tourism");
        String leisure = elem.getTag("leisure");
        String office = elem.getTag("office");
        String craft = elem.getTag("craft");
        String landuse = elem.getTag("landuse");
        String building = elem.getTag("building");
        String publicTransport = elem.getTag("public_transport");
        String highway = elem.getTag("highway");

        String category;
        int priority;

        if (place != null) {
            switch (place) {
                case "city":
                case "town":
                    category = "Ciudad";
                    priority = 5;
                    break;
                case "suburb":
                case "neighbourhood":
                case "quarter":
                    category = "Colonia / Barrio";
                    priority = 4;
                    break;
                case "square":
                    category = "Plaza / Parque";
                    priority = 5;
                    break;
                case "village":
                case "hamlet":
                case "isolated_dwelling":
                    category = "Cantón / Localidad";
                    priority = 3;
                    break;
                default:
                    category = "Zona / Lugar";
                    priority = 3;
                    break;
            }
        } else if ("mall".equals(shop) || "department_store".equals(shop) || "retail".equals(landuse)) {
            category = "Plaza / Centro comercial";
            priority = 5;
        } else if ("marketplace".equals(amenity)) {
            category = "Mercado / Plaza";
            priority = 5;
        } else if (shop != null) {
            if ("supermarket".equals(shop) || "convenience".equals(shop) || "bakery".equals(shop)) {
                category = "Súper / Tienda";
            } else {
                category = "Comercio / Local";
            }
            priority = 4;
        } else if (healthcare != null || isHealthAmenity(amenity)) {
            category = "Salud / Farmacia";
            priority = 4;
        } else if (amenity != null) {
            switch (amenity) {
                case "restaurant":
                case "cafe":
                case "fast_food":
                case "food_court":
                case "ice_cream":
                case "bar":
                case "pub":
                    category = "Comida / Café";
                    priority = 4;
                    break;
                case "bank":
                case "atm":
                    category = "Banco / Cajero";
                    priority = 4;
                    break;
                case "fuel":
                    category = "Gasolinera";
                    priority = 4;
                    break;
                case "school":
                case "university":
                case "college":
                case "kindergarten":
                    category = "Educación";
                    priority = 4;
                    break;
                case "place_of_worship":
                    category = "Iglesia";
                    priority = 3;
                    break;
                case "police":
                case "fire_station":
                case "townhall":
                case "courthouse":
                case "post_office":
                case "community_centre":
                    category = "Servicio público";
                    priority = 4;
                    break;
                case "bus_station":
                case "parking":
                case "taxi":
                    category = "Transporte";
                    priority = 3;
                    break;
                default:
                    category = "Punto de interés";
                    priority = 3;
                    break;
            }
        } else if (tourism != null) {
            category = "Turismo / Hotel";
            priority = 4;
        } else if (leisure != null) {
            category = "Parque / Recreación";
            priority = 4;
        } else if (office != null || craft != null) {
            category = "Oficina / Servicio";
            priority = 4;
        } else if (publicTransport != null || "bus_stop".equals(highway)) {
            category = "Parada / Transporte";
            priority = 3;
        } else if (building != null) {
            category = "Edificio / Local";
            priority = 3;
        } else if ("commercial".equals(landuse) || "industrial".equals(landuse)) {
            category = "Zona comercial";
            priority = 3;
        } else if (highway != null) {
            category = "Calle / Vía";
            priority = isWay ? 1 : 2;
        } else {
            return;
        }

        String altName = elem.getTag("alt_name");
        String shortName = elem.getTag("short_name");
        String brand = elem.getTag("brand");
        String addrStreet = elem.getTag("addr:street");
        String addrSuburb = elem.getTag("addr:suburb");
        String addrCity = elem.getTag("addr:city");

        StringBuilder sub = new StringBuilder();
        appendPart(sub, addrStreet);
        appendPart(sub, addrSuburb);
        appendPart(sub, addrCity);
        String subtitle = sub.length() > 0 ? sub.toString() : "El Salvador (Offline)";

        StringBuilder searchRaw = new StringBuilder(name);
        if (altName != null) searchRaw.append(' ').append(altName);
        if (shortName != null) searchRaw.append(' ').append(shortName);
        if (brand != null) searchRaw.append(' ').append(brand);
        searchRaw.append(' ').append(category).append(' ').append(subtitle);

        String normalizedName = normalizeText(name);
        if (normalizedName.length() < 2) return;
        String searchText = normalizeText(searchRaw.toString());

        double cellScale = (priority <= 1) ? 80.0 : 350.0;
        String key = normalizedName + "|" + (int) (lat * cellScale) + "|" + (int) (lon * cellScale);
        PoiEntry existing = dedup.get(key);
        if (existing == null || priority > existing.rankPriority) {
            dedup.put(key, new PoiEntry(name, searchText, category, subtitle, lat, lon, priority));
        }
    }

    private static boolean isHealthAmenity(String amenity) {
        return "hospital".equals(amenity)
            || "clinic".equals(amenity)
            || "doctors".equals(amenity)
            || "pharmacy".equals(amenity)
            || "dentist".equals(amenity);
    }

    private static void appendPart(StringBuilder sb, String part) {
        if (part == null) return;
        String trimmed = part.trim();
        if (trimmed.isEmpty()) return;
        if (sb.length() > 0) sb.append(", ");
        sb.append(trimmed);
    }

    private static String firstNonBlank(String... values) {
        for (String v : values) {
            if (v != null && !v.trim().isEmpty()) {
                return v.trim();
            }
        }
        return null;
    }

    private static String sanitizeTab(String s) {
        return s.replace('\t', ' ').replace('\n', ' ').replace('\r', ' ').trim();
    }

    private static String normalizeText(String raw) {
        String decomposed = Normalizer.normalize(raw.trim(), Normalizer.Form.NFD);
        String withoutAccents = DIACRITICS_REGEX.matcher(decomposed).replaceAll("");
        return NON_ALNUM_REGEX.matcher(withoutAccents.toLowerCase(Locale.ROOT)).replaceAll(" ").trim();
    }

    private static boolean isInsideSvBounds(double lat, double lon) {
        return lat >= 13.00 && lat <= 14.55 && lon >= -90.25 && lon <= -87.60;
    }

    private static long packCoord(double lat, double lon) {
        long latE7 = Math.round(lat * 1e7);
        long lonE7 = Math.round(lon * 1e7);
        return (latE7 << 32) | (lonE7 & 0xFFFFFFFFL);
    }

    private static double unpackLat(long packed) {
        return ((int) (packed >> 32)) / 1e7;
    }

    private static double unpackLon(long packed) {
        return ((int) packed) / 1e7;
    }

    private static void sortParallelNodes(long[] ids, long[] coords, int count) {
        // Simple shell/insertion hybrid if PBF ever arrives unsorted (Geofabrik PBF is normally pre-sorted)
        Integer[] order = new Integer[count];
        for (int i = 0; i < count; i++) order[i] = i;
        Arrays.sort(order, (a, b) -> Long.compare(ids[a], ids[b]));
        long[] sortedIds = new long[count];
        long[] sortedCoords = new long[count];
        for (int i = 0; i < count; i++) {
            int idx = order[i];
            sortedIds[i] = ids[idx];
            sortedCoords[i] = coords[idx];
        }
        System.arraycopy(sortedIds, 0, ids, 0, count);
        System.arraycopy(sortedCoords, 0, coords, 0, count);
    }

    private static void downloadIfMissing(String urlStr, File dest) throws IOException {
        if (dest.exists() && dest.length() > 1_000_000L) {
            System.out.println("Using cached " + dest.getName() + " (" + (dest.length() / 1024) + " KB)");
            return;
        }
        System.out.println("Downloading " + urlStr + " -> " + dest.getAbsolutePath());
        URI currentUri = URI.create(urlStr);
        HttpURLConnection conn = null;
        for (int hops = 0; hops < 6; hops++) {
            conn = (HttpURLConnection) currentUri.toURL().openConnection();
            conn.setInstanceFollowRedirects(false);
            conn.setConnectTimeout(30_000);
            conn.setReadTimeout(180_000);
            conn.setRequestProperty("User-Agent", "RutaSV-Offline-Builder/1.0");
            int code = conn.getResponseCode();
            if (code == 301 || code == 302 || code == 303 || code == 307 || code == 308) {
                String loc = conn.getHeaderField("Location");
                conn.disconnect();
                if (loc == null || loc.isEmpty()) {
                    throw new IOException("Redirect without Location from " + currentUri);
                }
                currentUri = currentUri.resolve(loc);
                continue;
            }
            if (code < 200 || code >= 300) {
                conn.disconnect();
                throw new IOException("HTTP " + code + " downloading " + currentUri);
            }
            break;
        }
        if (conn == null) {
            throw new IOException("Failed to connect to " + urlStr);
        }
        File part = new File(dest.getAbsolutePath() + ".part");
        try (InputStream in = new BufferedInputStream(conn.getInputStream());
             FileOutputStream out = new FileOutputStream(part)) {
            byte[] buf = new byte[65536];
            int n;
            while ((n = in.read(buf)) != -1) {
                out.write(buf, 0, n);
            }
        } finally {
            conn.disconnect();
        }
        if (dest.exists()) dest.delete();
        if (!part.renameTo(dest)) {
            throw new IOException("Could not rename " + part + " to " + dest);
        }
        System.out.println("Downloaded " + dest.getName() + " (" + (dest.length() / 1024) + " KB)");
    }

    private static void zipDirectory(File sourceDir, File zipFile) throws IOException {
        Path base = sourceDir.toPath();
        File part = new File(zipFile.getAbsolutePath() + ".part");
        try (ZipOutputStream zos = new ZipOutputStream(new BufferedOutputStream(new FileOutputStream(part)))) {
            zipWalk(base, sourceDir, zos);
        }
        if (zipFile.exists()) zipFile.delete();
        if (!part.renameTo(zipFile)) {
            throw new IOException("Could not rename " + part + " to " + zipFile);
        }
    }

    private static void zipWalk(Path base, File current, ZipOutputStream zos) throws IOException {
        File[] children = current.listFiles();
        if (children == null) return;
        byte[] buf = new byte[65536];
        for (File child : children) {
            if (child.isDirectory()) {
                zipWalk(base, child, zos);
            } else {
                String rel = base.relativize(child.toPath()).toString().replace('\\', '/');
                zos.putNextEntry(new ZipEntry(rel));
                try (FileInputStream fis = new FileInputStream(child)) {
                    int n;
                    while ((n = fis.read(buf)) != -1) {
                        zos.write(buf, 0, n);
                    }
                }
                zos.closeEntry();
            }
        }
    }

    private static boolean hasTurnCostsArchive(File zipFile) {
        if (!zipFile.exists() || zipFile.length() < 1_000_000L) return false;
        try (java.util.zip.ZipFile zf = new java.util.zip.ZipFile(zipFile)) {
            return zf.getEntry(".sv_graph_tc2") != null && zf.getEntry("turn_costs") != null;
        } catch (IOException e) {
            return false;
        }
    }

    private static void deleteRecursively(File file) {
        if (!file.exists()) return;
        File[] children = file.listFiles();
        if (children != null) {
            for (File c : children) deleteRecursively(c);
        }
        file.delete();
    }
}
