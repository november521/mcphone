package com.november.mcphone.platform.client;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;

import java.awt.Rectangle;
import java.util.function.Consumer;
import java.util.function.IntBinaryOperator;

/** 向回调提供设备区域的 ABGR 像素，左上角为原点，读像素的函数仅在回调内有效。 */
public final class PhoneDesktopCapture {
    private PhoneDesktopCapture() {}

    public static void capture(Rectangle crop, Consumer<IntBinaryOperator> receiver) {
        var target = Minecraft.getInstance().getMainRenderTarget();
        // 旧版沿用原版纹理下载接口。模糊只读 RGB，省掉整窗逐像素补 alpha 和上下翻转。
        try (var image = new NativeImage(target.width, target.height, false)) {
            RenderSystem.bindTexture(target.getColorTextureId());
            image.downloadTexture(0, false);
            int firstRow = target.height - crop.y - 1;
            receiver.accept((x, y) -> image.getPixelRGBA(crop.x + x, firstRow - y));
        }
    }
}
