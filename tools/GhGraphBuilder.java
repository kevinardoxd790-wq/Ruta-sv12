import com.graphhopper.GHRequest;
import com.graphhopper.GHResponse;
import com.graphhopper.GraphHopper;
import com.graphhopper.config.CHProfile;
import com.graphhopper.config.Profile;
import com.graphhopper.reader.ReaderElement;
import com.graphhopper.reader.ReaderNode;
import com.graphhopper.reader.ReaderRelation;
import com.graphhopper.reader.ReaderWay;
import com.graphhopper.reader.osm.OSMInputFile;
import com.graphhopper.routing.DefaultWeightingFactory;
import com.graphhopper.routing.WeightingFactory;
import com.graphhopper.routing.ev.BooleanEncodedValue;
import com.graphhopper.routing.ev.DecimalEncodedValue;
import com.graphhopper.routing.ev.EnumEncodedValue;
import com.graphhopper.routing.ev.IntEncodedValue;
import com.graphhopper.routing.ev.Lanes;
import com.graphhopper.routing.ev.RoadClass;
import com.graphhopper.routing.ev.RoadEnvironment;
import com.graphhopper.routing.ev.Smoothness;
import com.graphhopper.routing.ev.Surface;
import com.graphhopper.routing.ev.TrackType;
import com.graphhopper.routing.util.EncodingManager;
import com.graphhopper.routing.util.FlagEncoder;
import com.graphhopper.routing.weighting.Weighting;
import com.graphhopper.util.EdgeIteratorState;
import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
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
import java.util.zip.GZIPInputStream;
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
        File signalsGzFile = new File(assetsDir, "el-salvador-signals.dat");
        File overtureFile = resolveOvertureFile(assetsDir);

        boolean forcePois = "true".equalsIgnoreCase(System.getenv("FORCE_REBUILD_POIS"));
        boolean needGraph = !hasTurnCostsArchive(ghZipFile);
        boolean needPois = forcePois
            || !poisGzFile.exists()
            || poisGzFile.length() < 2_500_000L;
        boolean needSignals = !signalsGzFile.exists() || signalsGzFile.length() < 100L;

        if (needGraph || needPois || needSignals) {
            downloadIfMissing(GEOFABRIK_SV_PBF_URL, pbfFile);
        }

        if (needPois || needSignals) {
            buildElSalvadorPoiIndex(pbfFile, overtureFile, poisGzFile, signalsGzFile);
        } else {
            System.out.println("Using cached " + poisGzFile.getName() + " (" + (poisGzFile.length() / 1024) + " KB)");
            System.out.println("Using cached " + signalsGzFile.getName() + " (" + (signalsGzFile.length() / 1024) + " KB)");
        }

        new File(assetsDir, "el-salvador-gh.zip").delete();
        if (needGraph) {
            File graphDir = new File(tmpDir, "el-salvador-gh");
            deleteRecursively(graphDir);
            graphDir.mkdirs();

            GraphHopper hopper = new GraphHopper() {
                @Override
                protected WeightingFactory createWeightingFactory() {
                    final DefaultWeightingFactory baseFactory =
                        new DefaultWeightingFactory(getGraphHopperStorage(), getEncodingManager());
                    final EncodingManager em = getEncodingManager();
                    final EnumEncodedValue<RoadClass> roadClassEnc =
                        em.hasEncodedValue(RoadClass.KEY)
                            ? em.getEnumEncodedValue(RoadClass.KEY, RoadClass.class)
                            : null;
                    final EnumEncodedValue<RoadEnvironment> roadEnvEnc =
                        em.hasEncodedValue(RoadEnvironment.KEY)
                            ? em.getEnumEncodedValue(RoadEnvironment.KEY, RoadEnvironment.class)
                            : null;
                    final EnumEncodedValue<Surface> surfaceEnc =
                        em.hasEncodedValue(Surface.KEY)
                            ? em.getEnumEncodedValue(Surface.KEY, Surface.class)
                            : null;
                    final EnumEncodedValue<Smoothness> smoothnessEnc =
                        em.hasEncodedValue(Smoothness.KEY)
                            ? em.getEnumEncodedValue(Smoothness.KEY, Smoothness.class)
                            : null;
                    final EnumEncodedValue<TrackType> trackTypeEnc =
                        em.hasEncodedValue(TrackType.KEY)
                            ? em.getEnumEncodedValue(TrackType.KEY, TrackType.class)
                            : null;
                    final IntEncodedValue lanesEnc =
                        em.hasEncodedValue(Lanes.KEY)
                            ? em.getIntEncodedValue(Lanes.KEY)
                            : null;
                    final String carAccessKey = EncodingManager.getKey("car", "access");
                    final BooleanEncodedValue carAccessEnc =
                        em.hasEncodedValue(carAccessKey)
                            ? em.getBooleanEncodedValue(carAccessKey)
                            : null;
                    final String carAvgSpeedKey = EncodingManager.getKey("car", "average_speed");
                    final DecimalEncodedValue avgSpeedEnc =
                        em.hasEncodedValue(carAvgSpeedKey)
                            ? em.getDecimalEncodedValue(carAvgSpeedKey)
                            : null;
                    return (profile, hints, disableTurnCosts) -> {
                        Weighting base = baseFactory.createWeighting(profile, hints, disableTurnCosts);
                        if ("car".equals(profile.getName())) {
                            return wrapMainRoadCarWeighting(
                                base,
                                carAccessEnc,
                                avgSpeedEnc,
                                roadClassEnc,
                                roadEnvEnc,
                                surfaceEnc,
                                smoothnessEnc,
                                trackTypeEnc,
                                lanesEnc
                            );
                        }
                        return base;
                    };
                }
            };
            hopper.setOSMFile(pbfFile.getAbsolutePath());
            hopper.setGraphHopperLocation(graphDir.getAbsolutePath());
            hopper.getEncodingManagerBuilder().addIfAbsent(hopper.getTagParserFactory(), "road_class");
            hopper.getEncodingManagerBuilder().addIfAbsent(hopper.getTagParserFactory(), "road_class_link");
            hopper.getEncodingManagerBuilder().addIfAbsent(hopper.getTagParserFactory(), "road_environment");
            hopper.getEncodingManagerBuilder().addIfAbsent(hopper.getTagParserFactory(), "surface");
            hopper.getEncodingManagerBuilder().addIfAbsent(hopper.getTagParserFactory(), "smoothness");
            hopper.getEncodingManagerBuilder().addIfAbsent(hopper.getTagParserFactory(), "track_type");
            hopper.getEncodingManagerBuilder().addIfAbsent(hopper.getTagParserFactory(), "lanes");

            hopper.setProfiles(
                new Profile("car")
                    .setVehicle("car")
                    .setWeighting("fastest")
                    .setTurnCosts(true)
                    .putHint("u_turn_costs", 180),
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
                "El Salvador GraphHopper (main-road + paved + turn_costs=true) smoke test OK! San Salvador -> Santa Ana: "
                    + Math.round(carTest.getBest().getDistance() / 1000.0)
                    + " km"
            );

            // Smoke test 2: San Salvador -> Teotepeque (should favor paved main highways over lonely Las Cumbres/cantones)
            GHResponse teoTest = hopper.route(
                new GHRequest(13.6929, -89.2182, 13.5880, -89.5170)
                    .setProfile("car")
                    .setAlgorithm("astarbi")
                    .putHint("ch.disable", true)
            );
            if (!teoTest.hasErrors()) {
                System.out.println(
                    "Teotepeque route check: "
                        + Math.round(teoTest.getBest().getDistance() / 1000.0) + " km, "
                        + Math.round(teoTest.getBest().getTime() / 60000.0) + " min"
                );
            }
            hopper.close();

            new File(graphDir, ".sv_graph_tc5").createNewFile();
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

    private static File resolveOvertureFile(File assetsDir) {
        File[] candidates = new File[] {
            new File("tools/overture-sv-places.dat"),
            new File("../tools/overture-sv-places.dat"),
            new File(assetsDir, "../../../tools/overture-sv-places.dat")
        };
        for (File candidate : candidates) {
            if (candidate.exists() && candidate.isFile() && candidate.length() > 100_000L) {
                return candidate;
            }
        }
        return null;
    }

    private static void buildElSalvadorPoiIndex(
        File pbfFile,
        File overtureFile,
        File outGzFile,
        File outSignalsGzFile
    ) throws Exception {
        System.out.println("Extracting all El Salvador POIs, traffic signals, relations, plazas & places from " + pbfFile.getName() + "...");
        int cap = 1_048_576;
        long[] nodeIds = new long[cap];
        long[] nodeCoords = new long[cap];
        int nodeCount = 0;
        long lastId = Long.MIN_VALUE;
        boolean monotonic = true;

        int wayCap = 262_144;
        long[] wayIds = new long[wayCap];
        long[] wayCoords = new long[wayCap];
        int wayCount = 0;
        long lastWayId = Long.MIN_VALUE;
        boolean monotonicWays = true;

        Map<String, PoiEntry> dedup = new HashMap<>(131_072);
        Map<String, double[]> signalDedup = new HashMap<>(4_096);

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
                        String hw = node.getTag("highway");
                        String ts = node.getTag("traffic_signals");
                        String cr = node.getTag("crossing");
                        if ("traffic_signals".equals(hw) || "traffic_signals".equals(ts) || "traffic_signals".equals(cr)) {
                            String sigKey = (int) Math.round(lat * 8000.0) + "|" + (int) Math.round(lon * 8000.0);
                            signalDedup.putIfAbsent(sigKey, new double[] { lat, lon });
                        }
                        addElementIfRelevant(node, lat, lon, false, dedup);
                    }
                } else if (elem.isType(ReaderElement.WAY)) {
                    if (!monotonic) {
                        sortParallelNodes(nodeIds, nodeCoords, nodeCount);
                        monotonic = true;
                    }
                    ReaderWay way = (ReaderWay) elem;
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
                            long wayId = way.getId();
                            if (wayCount == wayIds.length) {
                                int nextWayCap = wayIds.length + (wayIds.length >> 1);
                                wayIds = Arrays.copyOf(wayIds, nextWayCap);
                                wayCoords = Arrays.copyOf(wayCoords, nextWayCap);
                            }
                            if (wayId < lastWayId) monotonicWays = false;
                            lastWayId = wayId;
                            wayIds[wayCount] = wayId;
                            wayCoords[wayCount] = packCoord(avgLat, avgLon);
                            wayCount++;

                            if (way.hasTags()) {
                                addElementIfRelevant(way, avgLat, avgLon, true, dedup);
                            }
                        }
                    }
                } else if (elem.isType(ReaderElement.RELATION)) {
                    if (!monotonic) {
                        sortParallelNodes(nodeIds, nodeCoords, nodeCount);
                        monotonic = true;
                    }
                    if (!monotonicWays) {
                        sortParallelNodes(wayIds, wayCoords, wayCount);
                        monotonicWays = true;
                    }
                    ReaderRelation rel = (ReaderRelation) elem;
                    if (!rel.hasTags()) continue;
                    String relType = rel.getTag("type");
                    if ("route".equals(relType)
                        || "route_master".equals(relType)
                        || "restriction".equals(relType)
                        || "boundary".equals(relType)
                        || "associatedStreet".equals(relType)) {
                        continue;
                    }
                    var members = rel.getMembers();
                    if (members == null || members.isEmpty()) continue;

                    double outerLat = 0.0;
                    double outerLon = 0.0;
                    int outerHits = 0;
                    double anyLat = 0.0;
                    double anyLon = 0.0;
                    int anyHits = 0;

                    for (ReaderRelation.Member member : members) {
                        long packed = Long.MIN_VALUE;
                        if (member.getType() == ReaderRelation.Member.WAY) {
                            int idx = Arrays.binarySearch(wayIds, 0, wayCount, member.getRef());
                            if (idx >= 0) packed = wayCoords[idx];
                        } else if (member.getType() == ReaderRelation.Member.NODE) {
                            int idx = Arrays.binarySearch(nodeIds, 0, nodeCount, member.getRef());
                            if (idx >= 0) packed = nodeCoords[idx];
                        }
                        if (packed != Long.MIN_VALUE) {
                            double lat = unpackLat(packed);
                            double lon = unpackLon(packed);
                            if ("outer".equals(member.getRole())) {
                                outerLat += lat;
                                outerLon += lon;
                                outerHits++;
                            }
                            anyLat += lat;
                            anyLon += lon;
                            anyHits++;
                        }
                    }

                    int useHits = outerHits > 0 ? outerHits : anyHits;
                    if (useHits > 0) {
                        double avgLat = (outerHits > 0 ? outerLat : anyLat) / useHits;
                        double avgLon = (outerHits > 0 ? outerLon : anyLon) / useHits;
                        if (isInsideSvBounds(avgLat, avgLon)) {
                            addElementIfRelevant(rel, avgLat, avgLon, true, dedup);
                        }
                    }
                }
            }
        }

        int osmCount = dedup.size();
        int overtureLoaded = 0;
        if (overtureFile != null) {
            System.out.println("Merging Overture Maps places from " + overtureFile.getAbsolutePath() + "...");
            try (BufferedReader br = new BufferedReader(
                new InputStreamReader(
                    new GZIPInputStream(new BufferedInputStream(new FileInputStream(overtureFile))),
                    StandardCharsets.UTF_8
                ),
                32768
            )) {
                String line;
                while ((line = br.readLine()) != null) {
                    String[] parts = line.split("\t", -1);
                    if (parts.length < 7) continue;
                    String name = cleanOvertureField(parts[0]);
                    if (name.length() < 2) continue;
                    String category = cleanOvertureField(parts[2]);
                    if (category.isEmpty()) category = "Comercio / Local";
                    String subtitle = cleanOvertureSubtitle(parts[3]);
                    double lat;
                    double lon;
                    int priority;
                    try {
                        lat = Double.parseDouble(parts[4].trim());
                        lon = Double.parseDouble(parts[5].trim());
                        priority = Integer.parseInt(parts[6].trim());
                    } catch (NumberFormatException ignored) {
                        continue;
                    }
                    if (!isInsideSvBounds(lat, lon)) continue;

                    String normalizedName = normalizeText(name);
                    if (normalizedName.length() < 2) continue;
                    String rawSearch = cleanOvertureField(parts[1]) + " " + category + " " + subtitle;
                    String searchText = normalizeText(rawSearch);
                    if (searchText.length() < 2) searchText = normalizedName;

                    double cellScale = (priority <= 1) ? 80.0 : 350.0;
                    String key = normalizedName + "|" + (int) (lat * cellScale) + "|" + (int) (lon * cellScale);
                    PoiEntry existing = dedup.get(key);
                    if (existing == null || priority > existing.rankPriority) {
                        dedup.put(key, new PoiEntry(name, searchText, category, subtitle, lat, lon, priority));
                    } else if ("El Salvador (Offline)".equals(existing.subtitle)
                        && !"El Salvador (Offline)".equals(subtitle)) {
                        dedup.put(
                            key,
                            new PoiEntry(
                                existing.name,
                                existing.searchText + " " + searchText,
                                existing.category,
                                subtitle,
                                existing.lat,
                                existing.lon,
                                existing.rankPriority
                            )
                        );
                    }
                    overtureLoaded++;
                }
            }
        }
        System.out.println("Combined POIs: OSM=" + osmCount + ", Overture read=" + overtureLoaded + ", unique merged=" + dedup.size());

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

        File sigPart = new File(outSignalsGzFile.getAbsolutePath() + ".part");
        try (BufferedWriter writer = new BufferedWriter(
            new OutputStreamWriter(
                new GZIPOutputStream(new BufferedOutputStream(new FileOutputStream(sigPart))),
                StandardCharsets.UTF_8
            )
        )) {
            for (double[] coord : signalDedup.values()) {
                writer.write(String.format(Locale.US, "%.6f\t%.6f\n", coord[0], coord[1]));
            }
        }
        if (outSignalsGzFile.exists()) outSignalsGzFile.delete();
        if (!sigPart.renameTo(outSignalsGzFile)) {
            throw new IOException("Could not rename " + sigPart + " to " + outSignalsGzFile);
        }
        System.out.println(
            "Created " + outSignalsGzFile.getName() + " with " + signalDedup.size()
                + " traffic signals (" + outSignalsGzFile.length() + " B)"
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
        String trafficSignals = elem.getTag("traffic_signals");
        String aeroway = elem.getTag("aeroway");
        String historic = elem.getTag("historic");
        String manMade = elem.getTag("man_made");
        String operator = elem.getTag("operator");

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
        } else if ("traffic_signals".equals(highway) || "traffic_signals".equals(trafficSignals)) {
            category = "Semáforo";
            priority = 3;
            if (name == null || name.isEmpty()) name = "Semáforo";
        } else if (aeroway != null) {
            category = "Aeropuerto / Helipuerto";
            priority = ("aerodrome".equals(aeroway) || "terminal".equals(aeroway)) ? 5 : 4;
        } else if (historic != null) {
            category = "Sitio histórico / Monumento";
            priority = 4;
        } else if (manMade != null) {
            category = "Punto de referencia";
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
        if (operator != null) searchRaw.append(' ').append(operator);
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

    private static String cleanOvertureField(String raw) {
        if (raw == null) return "";
        String cleaned = raw.replace("\"", "").trim();
        return cleaned.equalsIgnoreCase("null") ? "" : cleaned;
    }

    private static String cleanOvertureSubtitle(String raw) {
        if (raw == null) return "El Salvador (Offline)";
        String[] tokens = raw.split(",");
        StringBuilder sb = new StringBuilder();
        for (String token : tokens) {
            String s = token.replace("\"", "").trim();
            if (s.isEmpty() || s.equalsIgnoreCase("null")) continue;
            if (sb.length() > 0) sb.append(", ");
            sb.append(s);
        }
        return sb.length() > 0 ? sb.toString() : "El Salvador (Offline)";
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
        final int maxAttempts = 4;
        IOException lastError = null;
        for (int attempt = 1; attempt <= maxAttempts; attempt++) {
            try {
                downloadAttempt(urlStr, dest);
                return;
            } catch (IOException e) {
                lastError = e;
                System.err.println("Download attempt " + attempt + "/" + maxAttempts + " failed for " + dest.getName() + ": " + e.getMessage());
                if (attempt < maxAttempts) {
                    try {
                        Thread.sleep(2_000L * attempt);
                    } catch (InterruptedException ie) {
                        Thread.currentThread().interrupt();
                        throw new IOException("Download interrupted for " + dest.getName(), ie);
                    }
                }
            }
        }
        throw lastError != null ? lastError : new IOException("Failed to download " + urlStr);
    }

    private static void downloadAttempt(String urlStr, File dest) throws IOException {
        System.out.println("Downloading " + urlStr + " -> " + dest.getAbsolutePath());
        URI currentUri = URI.create(urlStr);
        HttpURLConnection conn = null;
        for (int hops = 0; hops < 6; hops++) {
            conn = (HttpURLConnection) currentUri.toURL().openConnection();
            conn.setInstanceFollowRedirects(false);
            conn.setConnectTimeout(60_000);
            conn.setReadTimeout(300_000);
            conn.setRequestProperty("User-Agent", "RutaSV-Offline-Builder/1.0");
            conn.setRequestProperty("Connection", "close");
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
        if (part.exists()) part.delete();
        try (InputStream in = new BufferedInputStream(conn.getInputStream());
             FileOutputStream out = new FileOutputStream(part)) {
            byte[] buf = new byte[65536];
            int n;
            while ((n = in.read(buf)) != -1) {
                out.write(buf, 0, n);
            }
        } catch (IOException e) {
            part.delete();
            throw e;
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

    private static Weighting wrapMainRoadCarWeighting(
        final Weighting delegate,
        final BooleanEncodedValue carAccessEnc,
        final DecimalEncodedValue avgSpeedEnc,
        final EnumEncodedValue<RoadClass> roadClassEnc,
        final EnumEncodedValue<RoadEnvironment> roadEnvEnc,
        final EnumEncodedValue<Surface> surfaceEnc,
        final EnumEncodedValue<Smoothness> smoothnessEnc,
        final EnumEncodedValue<TrackType> trackTypeEnc,
        final IntEncodedValue lanesEnc
    ) {
        return new Weighting() {
            @Override
            public double getMinWeight(double distance) {
                return delegate.getMinWeight(distance);
            }

            @Override
            public double calcEdgeWeight(EdgeIteratorState edgeState, boolean reverse) {
                if (carAccessEnc != null) {
                    boolean allowed = reverse ? edgeState.getReverse(carAccessEnc) : edgeState.get(carAccessEnc);
                    if (!allowed) return Double.POSITIVE_INFINITY;
                }
                double base = delegate.calcEdgeWeight(edgeState, reverse);
                if (Double.isInfinite(base) || Double.isNaN(base)) {
                    return base;
                }
                double penaltyFactor = 1.0;
                RoadClass rc = roadClassEnc != null ? edgeState.get(roadClassEnc) : RoadClass.OTHER;
                if (rc == RoadClass.MOTORWAY || rc == RoadClass.TRUNK) penaltyFactor = 1.0;
                else if (rc == RoadClass.PRIMARY) penaltyFactor = 1.10;
                else if (rc == RoadClass.SECONDARY) penaltyFactor = 1.45;
                else if (rc == RoadClass.TERTIARY) penaltyFactor = 2.00;
                else if (rc == RoadClass.UNCLASSIFIED) penaltyFactor = 3.20;
                else if (rc == RoadClass.RESIDENTIAL) penaltyFactor = 3.50;
                else if (rc == RoadClass.LIVING_STREET) penaltyFactor = 5.0;
                else if (rc == RoadClass.SERVICE) penaltyFactor = 9.0;
                else if (rc == RoadClass.TRACK) penaltyFactor = 25.0;
                else penaltyFactor = 1.45;

                if (surfaceEnc != null) {
                    Surface s = edgeState.get(surfaceEnc);
                    if (s == Surface.COBBLESTONE) penaltyFactor *= 2.2;
                    else if (s == Surface.COMPACTED || s == Surface.FINE_GRAVEL) penaltyFactor *= 3.0;
                    else if (s == Surface.UNPAVED || s == Surface.GRAVEL) penaltyFactor *= 4.0;
                    else if (s == Surface.GROUND || s == Surface.DIRT || s == Surface.GRASS || s == Surface.SAND || s == Surface.OTHER) {
                        penaltyFactor *= 6.0;
                    }
                }
                if (smoothnessEnc != null) {
                    Smoothness sm = edgeState.get(smoothnessEnc);
                    if (sm == Smoothness.BAD) penaltyFactor *= 2.0;
                    else if (sm == Smoothness.VERY_BAD) penaltyFactor *= 3.5;
                    else if (sm == Smoothness.HORRIBLE || sm == Smoothness.VERY_HORRIBLE || sm == Smoothness.IMPASSABLE) {
                        penaltyFactor *= 7.0;
                    }
                }
                if (trackTypeEnc != null) {
                    TrackType tt = edgeState.get(trackTypeEnc);
                    if (tt == TrackType.GRADE1) penaltyFactor *= 1.5;
                    else if (tt == TrackType.GRADE2) penaltyFactor *= 3.0;
                    else if (tt == TrackType.GRADE3) penaltyFactor *= 5.0;
                    else if (tt == TrackType.GRADE4 || tt == TrackType.GRADE5) penaltyFactor *= 10.0;
                }
                if (lanesEnc != null) {
                    int lanes = edgeState.get(lanesEnc);
                    if (lanes == 1 && rc != RoadClass.MOTORWAY && rc != RoadClass.TRUNK) {
                        penaltyFactor *= 1.45;
                    } else if (lanes == 0 && (rc == RoadClass.SECONDARY || rc == RoadClass.TERTIARY || rc == RoadClass.UNCLASSIFIED)) {
                        penaltyFactor *= 1.15;
                    }
                }
                if (avgSpeedEnc != null && (rc == RoadClass.SECONDARY || rc == RoadClass.TERTIARY || rc == RoadClass.UNCLASSIFIED)) {
                    double spd = reverse ? edgeState.getReverse(avgSpeedEnc) : edgeState.get(avgSpeedEnc);
                    if (spd > 0.0 && spd <= 30.0) {
                        penaltyFactor *= 1.25;
                    }
                }
                if (roadEnvEnc != null) {
                    RoadEnvironment env = edgeState.get(roadEnvEnc);
                    if (env == RoadEnvironment.FERRY) penaltyFactor = Math.max(penaltyFactor, 30.0);
                    else if (env == RoadEnvironment.FORD) penaltyFactor = Math.max(penaltyFactor, 8.0);
                }
                return base * penaltyFactor;
            }

            @Override
            public long calcEdgeMillis(EdgeIteratorState edgeState, boolean reverse) {
                return delegate.calcEdgeMillis(edgeState, reverse);
            }

            @Override
            public double calcTurnWeight(int inEdge, int viaNode, int outEdge) {
                return delegate.calcTurnWeight(inEdge, viaNode, outEdge);
            }

            @Override
            public long calcTurnMillis(int inEdge, int viaNode, int outEdge) {
                return delegate.calcTurnMillis(inEdge, viaNode, outEdge);
            }

            @Override
            public boolean hasTurnCosts() {
                return delegate.hasTurnCosts();
            }

            @Override
            public FlagEncoder getFlagEncoder() {
                return delegate.getFlagEncoder();
            }

            @Override
            public String getName() {
                return delegate.getName();
            }
        };
    }

    private static boolean hasTurnCostsArchive(File zipFile) {
        if (!zipFile.exists() || zipFile.length() < 1_000_000L) return false;
        try (java.util.zip.ZipFile zf = new java.util.zip.ZipFile(zipFile)) {
            return zf.getEntry(".sv_graph_tc5") != null && zf.getEntry("turn_costs") != null;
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
