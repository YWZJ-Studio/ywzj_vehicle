package org.ywzj.vehicle.custom;

import com.google.common.collect.ImmutableMap;
import com.google.common.collect.Maps;
import net.minecraft.resources.FileToIdConverter;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import org.jetbrains.annotations.NotNull;
import org.mozillaa.javascript.Context;
import org.mozillaa.javascript.ContextFactory;
import org.mozillaa.javascript.Script;
import org.ywzj.vehicle.YwzjVehicle;

import java.io.IOException;
import java.io.Reader;
import java.util.*;

public class ScriptManager extends SimplePreparableReloadListener<Map<ResourceLocation, Script>> {

    private final FileToIdConverter filetoidconverter = new FileToIdConverter("scripts", ".js");
    private Map<ResourceLocation, Script> scripts = Map.of();

    @NotNull
    @Override
    public Map<ResourceLocation, Script> prepare(@NotNull ResourceManager manager, @NotNull ProfilerFiller pProfiler) {
        Map<ResourceLocation, Script> output = Maps.newHashMap();
        try (Context ctx = ContextFactory.getGlobal().enterContext()) {
            ctx.setInterpretedMode(false);
            for (Map.Entry<ResourceLocation, Resource> entry : filetoidconverter.listMatchingResources(manager).entrySet()) {
                ResourceLocation resourcelocation = entry.getKey();
                ResourceLocation id = filetoidconverter.fileToId(resourcelocation);
                try (Reader reader = entry.getValue().openAsReader()) {
                    Script compiled = ctx.compileReader(reader, entry.getKey().toString(), 1, null);
                    output.put(id, compiled);
                } catch (IOException | RuntimeException e) {
                    YwzjVehicle.LOGGER.error("Failed to compile script {}", resourcelocation, e);
                }
            }
        }
        return output;
    }

    @Override
    public void apply(@NotNull Map<ResourceLocation, Script> map, @NotNull ResourceManager manager, @NotNull ProfilerFiller pProfiler) {
        scripts = ImmutableMap.copyOf(map);
    }

    public Map<ResourceLocation, Script> getScripts() {
        return Collections.unmodifiableMap(scripts);
    }

    public Optional<Script> getScript(ResourceLocation resourcelocation) {
        return Optional.ofNullable(scripts.get(resourcelocation));
    }

    public Optional<Script> getScript(ResourceLocation id, List<ResourceLocation> scriptLibraries) {
        Script main = scripts.get(id);
        if (main == null || scriptLibraries == null || scriptLibraries.isEmpty()) {
            return Optional.ofNullable(main);
        }
        List<Script> libraries = new ArrayList<>();
        for (ResourceLocation libraryId : scriptLibraries) {
            getScript(libraryId).ifPresentOrElse(libraries::add,
                    () -> YwzjVehicle.LOGGER.warn("Script library not found: {}", libraryId));
        }
        return Optional.of((context, scope, thisObj) -> {
            for (Script library : libraries) {
                library.exec(context, scope, thisObj);
            }
            return main.exec(context, scope, thisObj);
        });
    }

}
