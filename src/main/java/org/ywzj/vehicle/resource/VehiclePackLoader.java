package org.ywzj.vehicle.resource;

import com.google.gson.JsonIOException;
import com.google.gson.JsonSyntaxException;
import net.minecraft.SharedConstants;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.FileToIdConverter;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.FilePackResources;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.metadata.pack.PackMetadataSection;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.packs.repository.RepositorySource;
import net.minecraft.server.packs.resources.IoSupplier;
import net.minecraft.server.packs.resources.MultiPackResourceManager;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.loading.FMLPaths;
import net.minecraftforge.resource.DelegatingPackResources;
import net.minecraftforge.resource.PathPackResources;
import org.apache.logging.log4j.Marker;
import org.apache.logging.log4j.MarkerManager;
import org.apache.maven.artifact.versioning.DefaultArtifactVersion;
import org.apache.maven.artifact.versioning.InvalidVersionSpecificationException;
import org.apache.maven.artifact.versioning.VersionRange;
import org.jetbrains.annotations.NotNull;
import org.ywzj.vehicle.YwzjVehicle;
import org.ywzj.vehicle.client.resource.vehicle.BaseDisplayPojo;
import org.ywzj.vehicle.custom.serialize.GsonUtil;
import org.ywzj.vehicle.util.GetJarResources;
import org.ywzj.vehicle.util.ResourceScanner;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

public enum VehiclePackLoader implements RepositorySource {

    INSTANCE;
    private static final Marker MARKER = MarkerManager.getMarker("VehiclePackFinder");
    public PackType packType;
    private static final String VEHICLE_PACKS_DIR = "limitless_vehicle";
    private static final Path VEHICLE_PACKS_PATH = FMLPaths.GAMEDIR.get().resolve(VEHICLE_PACKS_DIR);
    private static final Path VEHICLE_PACKS_BACKUP_PATH = FMLPaths.GAMEDIR.get().resolve("limitless_vehicle_backup");
    private static final String DEFAULT_VEHICLE_PACK_PATH = "default_vehicle";
    private List<VehiclePack> vehiclePacks;
    private List<PackIssue> issues = List.of();

    public record VehiclePack(Path path, PackMeta meta) {

        private PackResources open() {
            return Files.isDirectory(path)
                    ? new PathPackResources(meta.getNamespace(), false, path)
                    : new FilePackResources(meta.getNamespace(), path.toFile(), false);
        }

    }
    public record PackIssue(Path path, Component reason) {}

    static {
        try {
            File folder = VEHICLE_PACKS_PATH.toFile();
            if (!folder.isDirectory()) {
                Files.createDirectories(folder.toPath());
            }
            folder = VEHICLE_PACKS_BACKUP_PATH.toFile();
            if (!folder.isDirectory()) {
                Files.createDirectories(folder.toPath());
            }
        } catch (Exception e) {
            YwzjVehicle.LOGGER.warn(MARKER, "Failed to init vehicle resource directory...", e);
        }
    }

    public void scanVehiclePacks() {
        checkDefaultVehiclePack();
        YwzjVehicle.LOGGER.info(MARKER, "Start scanning for vehicle packs in {}", VEHICLE_PACKS_PATH);
        issues = buildVehiclePacks();
        for (PackIssue issue : issues) {
            YwzjVehicle.LOGGER.error(MARKER, "Vehicle pack {}: {}", issue.path(), issue.reason().getString());
        }
        if (!issues.isEmpty() && packType == PackType.SERVER_DATA) {
            throw new IllegalStateException("Vehicle pack validation failed; see the errors above.");
        }
        YwzjVehicle.LOGGER.info(MARKER, "Found {} possible vehicle pack(s)", vehiclePacks.size());
    }

    private void checkDefaultVehiclePack() {
        Path source = ModList.get().getModFileById(YwzjVehicle.MOD_ID).getFile().findResource(DEFAULT_VEHICLE_PACK_PATH);
        try {
            extractVehiclePack(source, readMeta(source), DEFAULT_VEHICLE_PACK_PATH);
        } catch (IOException | JsonSyntaxException | JsonIOException e) {
            YwzjVehicle.LOGGER.error(MARKER, "Failed to extract default vehicle pack", e);
        }
    }

    private List<PackIssue> buildVehiclePacks() {
        List<PackIssue> issues = new ArrayList<>();
        List<VehiclePack> bundled = new ArrayList<>();
        for (var mod : ModList.get().getModFiles()) {
            Path path = mod.getFile().findResource(VEHICLE_PACKS_DIR);
            if (Files.isDirectory(path)) {
                scanDirectory(path, bundled, issues);
            }
        }

        for (VehiclePack pack : bundled) {
            PackMeta meta = pack.meta();
            if (!meta.isExtract() || DEFAULT_VEHICLE_PACK_PATH.equals(meta.getNamespace())) {
                continue;
            }
            try {
                if (checkDependencies(meta).isEmpty()) {
                    extractVehiclePack(pack.path(), meta, meta.getNamespace());
                }
            } catch (IOException | JsonSyntaxException | JsonIOException | InvalidVersionSpecificationException e) {
                YwzjVehicle.LOGGER.warn(MARKER, "Failed to extract vehicle pack {}", pack.path(), e);
            }
        }

        List<VehiclePack> candidates = new ArrayList<>();
        scanDirectory(VEHICLE_PACKS_PATH, candidates, issues);
        candidates.addAll(bundled);
        Map<String, VehiclePack> packs = new LinkedHashMap<>();
        for (VehiclePack pack : candidates) {
            PackMeta meta = pack.meta();
            if (packs.containsKey(meta.getNamespace())) {
                if (!meta.isExtract() || pack.path().startsWith(VEHICLE_PACKS_PATH)) {
                    YwzjVehicle.LOGGER.warn(MARKER, "Skipping {}: namespace {} already loaded from {}",
                            pack.path(), meta.getNamespace(), packs.get(meta.getNamespace()).path());
                }
                continue;
            }
            try {
                List<Component> problems = checkDependencies(meta);
                if (!problems.isEmpty()) {
                    problems.forEach(reason -> issues.add(new PackIssue(pack.path(), reason)));
                    continue;
                }
                packs.put(meta.getNamespace(), pack);
                YwzjVehicle.LOGGER.info(MARKER, "- {}, Main namespace: {}", pack.path(), meta.getNamespace());
            } catch (InvalidVersionSpecificationException e) {
                YwzjVehicle.LOGGER.warn(MARKER, "Skipping unreadable vehicle pack {}", pack.path(), e);
            }
        }
        this.vehiclePacks = List.copyOf(packs.values());
        return List.copyOf(issues);
    }

    private static void extractVehiclePack(Path source, PackMeta meta, String folder) throws IOException {
        Path target = VEHICLE_PACKS_PATH.resolve(folder).normalize();
        if (!VEHICLE_PACKS_PATH.equals(target.getParent()) || meta == null || meta.getNamespace() == null
                || meta.getVersion() == null || meta.getVersion().isBlank()) {
            throw new IOException("Invalid vehicle pack: " + source);
        }
        if (Files.exists(target)) {
            try {
                PackMeta local = readMeta(target);
                if (local == null || !meta.getNamespace().equals(local.getNamespace()) || local.getVersion() == null) {
                    throw new IOException("Invalid local vehicle pack: " + target);
                }
                if (new DefaultArtifactVersion(local.getVersion()).compareTo(new DefaultArtifactVersion(meta.getVersion())) >= 0) {
                    return;
                }
            } catch (IOException | JsonSyntaxException | JsonIOException e) {
                if (!DEFAULT_VEHICLE_PACK_PATH.equals(folder)) {
                    throw e;
                }
                YwzjVehicle.LOGGER.warn(MARKER, "Restoring damaged default vehicle pack", e);
            }
            String timestamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMddHHmmssSSS"));
            Files.move(target, VEHICLE_PACKS_BACKUP_PATH.resolve(folder + "_" + timestamp));
        }
        GetJarResources.copyFolder(source, target);
        YwzjVehicle.LOGGER.info(MARKER, "Extracted vehicle pack {} {}", folder, meta.getVersion());
    }

    private void scanDirectory(Path path, List<VehiclePack> packs, List<PackIssue> issues) {
        try (DirectoryStream<Path> stream = Files.newDirectoryStream(path)) {
            for (Path entry : stream) {
                if (Files.isDirectory(entry)) {
                    if (Files.notExists(entry.resolve("vehicle_pack.meta.json"))) {
                        continue;
                    }
                } else if (!path.equals(VEHICLE_PACKS_PATH) || !entry.toString().endsWith(".zip")) {
                    continue;
                }
                try {
                    PackMeta meta = readMeta(entry);
                    if (meta == null || meta.getNamespace() == null || meta.getNamespace().isEmpty()
                            || !ResourceLocation.isValidNamespace(meta.getNamespace())) {
                        issues.add(new PackIssue(entry, Component.translatableWithFallback("screen.vehicle_packs.namespace", "Invalid or missing namespace in vehicle_pack.meta.json.")));
                        continue;
                    }
                    packs.add(new VehiclePack(entry, meta));
                } catch (IOException | JsonSyntaxException | JsonIOException e) {
                    YwzjVehicle.LOGGER.warn(MARKER, "Skipping unreadable vehicle pack {}", entry, e);
                }
            }
        } catch (IOException ioException) {
            YwzjVehicle.LOGGER.error(MARKER, "Failed to scan vehicle packs from {}", path, ioException);
        }
    }

    private static PackMeta readMeta(Path path) throws IOException {
        String filename = "vehicle_pack.meta.json";
        if (Files.isDirectory(path)) {
            try (var reader = Files.newBufferedReader(path.resolve(filename), StandardCharsets.UTF_8)) {
                return GsonUtil.GSON.fromJson(reader, PackMeta.class);
            }
        }
        try (ZipFile zip = new ZipFile(path.toFile())) {
            ZipEntry entry = zip.getEntry(filename);
            if (entry == null) {
                throw new IOException("Missing " + filename);
            }
            try (var reader = new InputStreamReader(zip.getInputStream(entry), StandardCharsets.UTF_8)) {
                return GsonUtil.GSON.fromJson(reader, PackMeta.class);
            }
        }
    }

    private static List<Component> checkDependencies(PackMeta meta) throws InvalidVersionSpecificationException {
        List<Component> problems = new ArrayList<>();
        if (meta.getDependencies() == null) {
            return problems;
        }
        for (var dependency : meta.getDependencies().entrySet()) {
            String id = dependency.getKey();
            String spec = dependency.getValue();
            if (spec == null || spec.isBlank()) {
                throw new InvalidVersionSpecificationException("Missing version for " + id);
            }
            VersionRange range = VersionRange.createFromVersionSpec(spec);
            var installed = ModList.get().getModContainerById(id).map(mod -> mod.getModInfo().getVersion());
            if (installed.isPresent() && range.containsVersion(installed.get())) {
                continue;
            }
            Component required = Component.literal(spec);
            if (range.getRestrictions().size() == 1) {
                var bound = range.getRestrictions().get(0);
                if (bound.getLowerBound() != null && bound.isLowerBoundInclusive() && bound.getUpperBound() == null) {
                    required = Component.translatableWithFallback("screen.vehicle_packs.minimum", "%s or newer", bound.getLowerBound().toString());
                }
            }
            problems.add(installed.isEmpty()
                    ? Component.translatableWithFallback("screen.vehicle_packs.missing", "%s is not installed. Required: %s.", id, required)
                    : Component.translatableWithFallback("screen.vehicle_packs.version", "%s: installed %s; required %s.", id, installed.get().toString(), required));
        }
        return problems;
    }

    @Override
    public void loadPacks(@NotNull Consumer<Pack> pOnLoad) {
        for (Pack pack : vehiclePacksAsResource()) {
            pOnLoad.accept(pack);
        }
    }

    private List<Pack> vehiclePacksAsResource() {
        List<Pack> packs = new ArrayList<>();
        for (VehiclePack vehiclePack : vehiclePacks) {
            PackMeta meta = vehiclePack.meta();
            PackMetadataSection metadata = new PackMetadataSection(Component.translatable(meta.getDescription()),
                    SharedConstants.getCurrentVersion().getPackVersion(packType));
            Pack pack = Pack.readMetaAndCreate("ywzj_vehicle_resources_" + meta.getNamespace(),
                    Component.translatable(meta.getTitle()), true, id -> {
                        PackResources resources = vehiclePack.open();
                        return new DelegatingPackResources(id, false, metadata, List.of(resources)) {
                            @Override
                            public IoSupplier<InputStream> getRootResource(String... paths) {
                                if (paths.length == 1 && paths[0].equals("pack.png")) {
                                    return resources.getRootResource("pack.png");
                                }
                                return null;
                            }
                        };
                    }, packType, Pack.Position.BOTTOM, PackSource.BUILT_IN);
            packs.add(pack);
        }
        return packs;
    }

    public Map<ResourceLocation, BaseDisplayPojo> scanVehicleDisplayDefinitions() {
        List<PackResources> resources = new ArrayList<>();
        for (VehiclePack vehiclePack : vehiclePacks) {
            resources.add(vehiclePack.open());
        }
        try (var manager = new MultiPackResourceManager(PackType.CLIENT_RESOURCES, resources)) {
            return ResourceScanner.scanDirectory(manager, FileToIdConverter.json("display/vehicle"),
                    GsonUtil.GSON, BaseDisplayPojo.class);
        }
    }

    public List<PackIssue> getIssues() {
        return issues;
    }

    public Path getPacksDirectory() {
        return VEHICLE_PACKS_PATH;
    }

    public List<VehiclePack> getVehiclePacks() {
        return vehiclePacks;
    }

}
