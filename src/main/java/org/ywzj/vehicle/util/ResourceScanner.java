package org.ywzj.vehicle.util;

import com.google.common.collect.Maps;
import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonParseException;
import com.google.gson.Strictness;
import com.google.gson.stream.JsonReader;
import net.minecraft.resources.FileToIdConverter;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import org.ywzj.vehicle.YwzjVehicle;

import java.io.IOException;
import java.io.Reader;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

public class ResourceScanner {

    public static final ExecutorService JSON_EXECUTOR = Executors.newFixedThreadPool(
            Math.max(1, Runtime.getRuntime().availableProcessors() * 2),
            new ThreadFactory() {

                private final AtomicInteger threadId = new AtomicInteger();

                @Override
                public Thread newThread(Runnable runnable) {
                    Thread thread = new Thread(runnable, "ywzj-json-loader-" + threadId.incrementAndGet());
                    thread.setDaemon(true);
                    return thread;
                }

            }
    );

    private record ParsedResource<T>(Identifier id, Identifier source, T data, Exception error) {

        static <T> ParsedResource<T> success(Identifier id, Identifier source, T data) {
            return new ParsedResource<>(id, source, data, null);
        }

        static <T> ParsedResource<T> failure(Identifier id, Identifier source, Exception error) {
            return new ParsedResource<>(id, source, null, error);
        }

    }

    /**
     * 扫描指定目录下的所有json文件<br/>
     * 与原版的scanDirectory方法的区别在于，查询结果是作为返回值返回的，而且允许注释<br/>
     * 对于相同的文件路径，只读取优先级最高的文件
     * @param pResourceManager 资源管理器
     * @param pName 目录名
     * @param pGson Gson实例
     * @return 扫描到的json文件
     */
    public static Map<Identifier, JsonElement> scanDirectory(ResourceManager pResourceManager, String pName, Gson pGson) {
        return scanDirectory(pResourceManager, FileToIdConverter.json(pName), pGson);
    }

    public static Map<Identifier, JsonElement> scanDirectory(ResourceManager pResourceManager, FileToIdConverter filetoidconverter, Gson pGson) {
        return scanDirectory(pResourceManager, filetoidconverter, pGson, JsonElement.class);
    }

    public static <T> Map<Identifier, T> scanDirectory(ResourceManager pResourceManager,
                                                              FileToIdConverter filetoidconverter,
                                                              Gson pGson,
                                                              Class<T> dataClass) {
        Map<Identifier, T> output = Maps.newHashMap();
        List<Future<ParsedResource<T>>> futures = new ArrayList<>();
        pGson.getAdapter(dataClass);
        for (Map.Entry<Identifier, Resource> entry : filetoidconverter.listMatchingResources(pResourceManager).entrySet()) {
            Identifier resourcelocation = entry.getKey();
            Identifier id = filetoidconverter.fileToId(resourcelocation);
            futures.add(JSON_EXECUTOR.submit(() -> {
                try (Reader reader = entry.getValue().openAsReader()) {
                    // 载具包允许中文注释，不能使用 26.3 强制严格模式的 GsonHelper。
                    JsonReader jsonReader = new JsonReader(reader);
                    jsonReader.setStrictness(Strictness.LENIENT);
                    T data = pGson.getAdapter(dataClass).read(jsonReader);
                    if (data == null) {
                        throw new JsonParseException("JSON data was null or empty");
                    }
                    return ParsedResource.success(id, resourcelocation, data);
                } catch (IllegalArgumentException | IOException | JsonParseException exception) {
                    return ParsedResource.failure(id, resourcelocation, exception);
                }
            }));
        }
        for (Future<ParsedResource<T>> future : futures) {
            try {
                ParsedResource<T> parsed = future.get();
                if (parsed.error() != null) {
                    YwzjVehicle.LOGGER.error("Couldn't parse data file {} from {}", parsed.id(), parsed.source(), parsed.error());
                    continue;
                }
                T previous = output.put(parsed.id(), parsed.data());
                if (previous != null) {
                    throw new IllegalStateException("Duplicate data file ignored with ID " + parsed.id());
                }
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException("Interrupted while parsing resource data", exception);
            } catch (ExecutionException exception) {
                throw new IllegalStateException("Unexpected error while parsing resource data", exception.getCause());
            }
        }
        return output;
    }

}
