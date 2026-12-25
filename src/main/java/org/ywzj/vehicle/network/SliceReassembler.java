package org.ywzj.vehicle.network;

import com.google.common.cache.Cache;
import com.google.common.cache.CacheBuilder;
import io.netty.buffer.Unpooled;
import io.netty.handler.codec.DecoderException;
import net.minecraft.network.FriendlyByteBuf;
import org.ywzj.vehicle.custom.CommonAssetsManager;

import java.util.Arrays;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

public class SliceReassembler {

    public static final int SLICE_SIZE = 256 * 1024;
    private static final int MAX_COMPRESSED_BYTES = 16 * 1024 * 1024;
    private static final int MAX_SLICES = MAX_COMPRESSED_BYTES / SLICE_SIZE;
    private static final Cache<UUID, Collector> collectors = CacheBuilder.newBuilder()
            .maximumSize(2).expireAfterWrite(1, TimeUnit.MINUTES).build();

    public static void validateSlice(int index, int total, int length) {
        if (total < 1 || total > MAX_SLICES || index < 0 || index >= total
                || length < 1 || length > SLICE_SIZE || (index < total - 1 && length != SLICE_SIZE)) {
            throw new DecoderException("Invalid vehicle asset slice " + index + "/" + total + " of " + length + " bytes");
        }
    }

    public static void receiveSlice(UUID id, int index, int total, byte[] data) {
        validateSlice(index, total, data.length);
        Collector collector = collectors.asMap().computeIfAbsent(id, key -> new Collector(total));
        if (collector.parts.length != total) {
            collectors.invalidate(id);
            throw new DecoderException("Inconsistent vehicle asset slice count");
        }
        if (collector.parts[index] != null) {
            return;
        }
        collector.parts[index] = data;
        if (++collector.received == total) {
            collectors.invalidate(id);
            var buf = new FriendlyByteBuf(Unpooled.wrappedBuffer(collector.parts));
            try {
                CommonAssetsManager.fromNetwork(buf);
            } finally {
                buf.release();
            }
        }
    }

    public static byte[][] sliceData(byte[] data) {
        if (data.length == 0 || data.length > MAX_COMPRESSED_BYTES) {
            throw new IllegalArgumentException("Invalid compressed vehicle assets size: " + data.length
                    + " bytes, max " + MAX_COMPRESSED_BYTES);
        }
        if (data.length <= SLICE_SIZE) {
            return new byte[][] { data };
        }
        int count = (data.length + SLICE_SIZE - 1) / SLICE_SIZE;
        byte[][] slices = new byte[count][];
        for (int i = 0; i < count; i++) {
            int start = i * SLICE_SIZE;
            slices[i] = Arrays.copyOfRange(data, start, Math.min(start + SLICE_SIZE, data.length));
        }
        return slices;
    }

    private static class Collector {

        final byte[][] parts;
        int received;

        Collector(int total) {
            parts = new byte[total][];
        }

    }

}
