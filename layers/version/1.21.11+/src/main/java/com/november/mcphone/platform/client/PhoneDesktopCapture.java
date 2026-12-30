package com.november.mcphone.platform.client;

import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.TextureFormat;
import com.november.mcphone.MCphone;
import com.november.mcphone.platform.client.port.PhoneGraphics;
import net.minecraft.client.Minecraft;

import java.awt.Rectangle;
import java.nio.ByteOrder;
import java.util.function.Consumer;
import java.util.function.IntBinaryOperator;

/** 只回读设备区域。原版截图回调会在渲染线程上逐像素转换整个游戏窗口。 */
public final class PhoneDesktopCapture {
    private PhoneDesktopCapture() {}

    public static void capture(Rectangle crop, Consumer<IntBinaryOperator> receiver) {
        var target = Minecraft.getInstance().getMainRenderTarget();
        var texture = target.getColorTexture();
        if (texture == null || texture.getFormat() != TextureFormat.RGBA8) return;
        var device = RenderSystem.getDevice();
        var encoder = device.createCommandEncoder();
        int width = crop.width, height = crop.height;
        int bottom = target.height - crop.y - height;
        int usage = GpuBuffer.USAGE_COPY_DST | GpuBuffer.USAGE_MAP_READ | GpuBuffer.USAGE_HINT_CLIENT_STORAGE;
        long capacity = PhoneGraphics.readbackBytes(texture, width, height);
        var buffer = device.createBuffer(() -> "MCphone desktop", usage, capacity);
        try {
            encoder.copyTextureToBuffer(texture, buffer, 0, () -> {
                try {
                    // 整块复制后立即解除映射，只在取样时换算上下方向。
                    int[] pixels;
                    try (buffer; var view = encoder.mapBuffer(buffer, true, false)) {
                        pixels = new int[width * height];
                        view.data().order(ByteOrder.LITTLE_ENDIAN).asIntBuffer().get(pixels);
                    }
                    receiver.accept((x, y) -> pixels[(height - y - 1) * width + x]);
                } catch (RuntimeException e) {
                    MCphone.LOGGER.warn("[MCphone] Could not read the desktop region", e);
                }
            }, 0, crop.x, bottom, width, height);
        } catch (RuntimeException | Error e) {
            buffer.close();
            throw e;
        }
    }
}
