package org.ywzj.vehicle.custom;

import io.netty.buffer.ByteBufInputStream;
import io.netty.buffer.ByteBufOutputStream;
import io.netty.buffer.Unpooled;
import io.netty.handler.codec.DecoderException;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.HashMap;
import java.util.Map;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

record CommonAssetsPayload(Map<ResourceLocation, String> models,
                           Map<ResourceLocation, String> animations,
                           Map<ResourceLocation, String> weapons,
                           Map<ResourceLocation, String> vehicles) {

    private static final int MAX_JSON_LENGTH = 1024 * 1024;
    private static final int MAX_UNCOMPRESSED_BYTES = 64 * 1024 * 1024;
    private static final int MAX_ENTRIES = 65536;

    byte[] compress() {
        var data = new FriendlyByteBuf(Unpooled.buffer(8192, MAX_UNCOMPRESSED_BYTES));
        try {
            writeMap(data, "structure model", models);
            writeMap(data, "structure animation", animations);
            writeMap(data, "weapon", weapons);
            writeMap(data, "vehicle", vehicles);
            var output = new ByteArrayOutputStream();
            try (var gzip = new GZIPOutputStream(output)) {
                data.readBytes(gzip, data.readableBytes());
            }
            return output.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException("Failed to compress vehicle assets", e);
        } finally {
            data.release();
        }
    }

    private static void writeMap(FriendlyByteBuf data, String type, Map<ResourceLocation, String> entries) {
        if (entries.size() > MAX_ENTRIES) {
            throw new IllegalArgumentException("Too many " + type + " entries: " + entries.size() + ", max " + MAX_ENTRIES);
        }
        data.writeVarInt(entries.size());
        entries.forEach((id, json) -> {
            if (json.length() > MAX_JSON_LENGTH) {
                throw new IllegalArgumentException("Oversized " + type + " " + id + ": " + json.length()
                        + " characters, max " + MAX_JSON_LENGTH);
            }
            try {
                data.writeResourceLocation(id);
                data.writeUtf(json, MAX_JSON_LENGTH);
            } catch (IndexOutOfBoundsException e) {
                throw new IllegalArgumentException("Vehicle assets exceed " + MAX_UNCOMPRESSED_BYTES
                        + " bytes while writing " + type + " " + id, e);
            }
        });
    }

    static CommonAssetsPayload decompress(FriendlyByteBuf compressed) throws IOException {
        var data = new FriendlyByteBuf(Unpooled.buffer(8192, MAX_UNCOMPRESSED_BYTES));
        try (var gzip = new GZIPInputStream(new ByteBufInputStream(compressed))) {
            gzip.transferTo(new ByteBufOutputStream(data));
            var models = readMap(data);
            var animations = readMap(data);
            var weapons = readMap(data);
            var vehicles = readMap(data);
            if (data.isReadable()) {
                throw new DecoderException("Trailing bytes in vehicle assets");
            }
            return new CommonAssetsPayload(models, animations, weapons, vehicles);
        } finally {
            data.release();
        }
    }

    private static Map<ResourceLocation, String> readMap(FriendlyByteBuf data) {
        int size = data.readVarInt();
        if (size < 0 || size > MAX_ENTRIES) {
            throw new DecoderException("Invalid vehicle asset count: " + size);
        }
        Map<ResourceLocation, String> entries = new HashMap<>();
        for (int i = 0; i < size; i++) {
            var id = data.readResourceLocation();
            if (entries.put(id, data.readUtf(MAX_JSON_LENGTH)) != null) {
                throw new DecoderException("Duplicate vehicle asset: " + id);
            }
        }
        return entries;
    }

}
