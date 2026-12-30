package com.november.mcphone.core.client;

import com.november.mcphone.platform.ResourceIds;

import com.mojang.blaze3d.platform.NativeImage;
import com.november.mcphone.MCphone;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;

import java.awt.AlphaComposite;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.IntSupplier;
import javax.imageio.ImageIO;

/**
 * 手机里所有"把一张外来的图弄进显存"的公共部分：读、缩、转、上传贴图。
 *
 * 为什么要有这一层
 *
 * 相册（{@link com.november.mcphone.feature.gallery.client.PhotoLibrary}）读的是硬盘上的截图，
 * 美西螈的图片消息读的是从服务端收到的一段字节，两者路径不同，但中间那几步——等比缩小、
 * ARGB 转 ABGR、注册成 DynamicTexture——一模一样，而且每一步都有不写下来就会踩的坑
 * （逐级减半、字节序、尺寸要在 register 之前取）。这些东西只该有一份。
 *
 * 线程
 *
 * 读盘、解码、缩放都可以在后台线程做，也应该在后台线程做（大图缩放放主线程会卡帧）。
 * 只有 {@link #upload} 必须在渲染线程——那是 GL 调用。
 *
 * 用 ImageIO 而不是 NativeImage.read
 *
 * 后者走的是 stb 的原生解码器，一段畸形的字节能把整个进程带走；而图片消息里的字节
 * 是【别的玩家发来的】。ImageIO 是纯 Java 的，解不动只会抛异常，接得住。
 */
public final class ImageCodec {

    private ImageCodec() {}

    /**
     * 一张已上传到显存的贴图。
     *
     * 必须带上宽高：把图等比塞进一个格子要用 GuiGraphics 的 11 参 blit，而那个重载需要
     * 纹理的真实尺寸才能算出源区域。缩过的图宽高比各不相同（截图有 16:9 也有窗口化的
     * 怪比例），不能写死。
     */
    public record Texture(ResourceLocation location, int width, int height) {}

    /** 渲染线程的访问序缓存。淘汰和清空时释放纹理，单独取走的条目由调用方释放。 */
    public static <K> Map<K, Texture> textureCache(IntSupplier limit) {
        return new LinkedHashMap<>(limit.getAsInt() + 1, .75f, true) {
            @Override protected boolean removeEldestEntry(Map.Entry<K, Texture> eldest) {
                if (size() <= limit.getAsInt()) return false;
                release(eldest.getValue());
                return true;
            }

            @Override public void clear() {
                values().forEach(ImageCodec::release);
                super.clear();
            }
        };
    }

    /**
     * 一张压好、可以直接发出去的 PNG。
     *
     * width/height 是【一帧】的大小，不一定是这张 PNG 的大小：动图的 png 是所有帧拼成的
     * 雪碧图（见 ChatImage 的"动图"一节），比一帧大好几倍。界面排版要的是一帧多大，
     * 所以这里记的是帧。
     *
     * frames = 1、frameMs = 0 就是一张普通静态图。
     */
    public record Encoded(byte[] png, int width, int height, int frames, int frameMs) {}

    /** 贴图 ResourceLocation 的自增序号，保证路径唯一且字符合法 */
    private static int textureSeq = 0;

    /**
     * 读盘 → 等比缩到长边不超过 maxSide → NativeImage。后台线程调用，失败返回 null。
     *
     * 解码那一步走 {@link #read}，所以 GIF 拿到的是合成好的第一帧——表情页里的缩略图与
     * 真发出去的那一张，这才是同一幅画面。
     */
    public static NativeImage readAndScale(Path path, int maxSide) {
        BufferedImage src = read(path);
        if (src == null) return null;   // 读不动的日志 read 已经记过了

        try {
            return toNative(scaleDown(src, maxSide));
        } catch (OutOfMemoryError e) {
            // 超大图（如 4K 全景）可能撑爆堆，吞掉当作加载失败，总比整个游戏崩掉强
            MCphone.LOGGER.warn("[MCphone] 图片过大，内存不足: {}", path.getFileName());
            return null;
        }
    }

    /** 同上，但源是内存里的一段字节（图片消息走这条）。解不动返回 null，绝不抛给调用方 */
    public static NativeImage decodeAndScale(byte[] data, int maxSide) {
        try (InputStream in = new ByteArrayInputStream(data)) {
            return scaleToNative(ImageIO.read(in), maxSide, "收到的图片");
        } catch (IOException | RuntimeException e) {
            // RuntimeException 也要接：畸形 PNG 在 ImageIO 里常常是数组越界而不是 IOException
            MCphone.LOGGER.warn("[MCphone] 图片解码失败: {}", e.getMessage());
            return null;
        } catch (OutOfMemoryError e) {
            MCphone.LOGGER.warn("[MCphone] 图片过大，内存不足");
            return null;
        }
    }

    /**
     * 读盘解码成一张原尺寸的图，不缩放。后台线程调用，失败返回 null。
     *
     * 单拎出来是因为压缩那条路要在同一张原图上压好几遍（压出来超上限就降一档重压，
     * 见 ChatImageSender）。而解码正是这条路上最贵的一步——一张 4096 的 PNG 解一遍
     * 就是一秒出头，每降一档重读一次文件的话，光解码就要花掉三四秒。
     *
     * GIF 拐个弯：ImageIO.read 给的是文件里的第一个子图，而子图可能只是画面的一小块，
     * 甚至是个 1×1 的占位帧（见 {@link GifCodec#firstFrame}）。那一格交给 GifCodec 铺好再回来。
     */
    public static BufferedImage read(Path path) {
        BufferedImage composed = GifCodec.firstFrame(path);
        if (composed != null) return composed;

        try (InputStream in = Files.newInputStream(path)) {
            BufferedImage src = ImageIO.read(in);
            if (src == null) MCphone.LOGGER.warn("[MCphone] 无法识别的图片: {}", path.getFileName());
            return src;
        } catch (IOException | RuntimeException e) {
            MCphone.LOGGER.warn("[MCphone] 读图失败 {}: {}", path.getFileName(), e.getMessage());
            return null;
        } catch (OutOfMemoryError e) {
            MCphone.LOGGER.warn("[MCphone] 图片过大，内存不足: {}", path.getFileName());
            return null;
        }
    }

    /**
     * 等比缩到长边不超过 maxSide → 编码成 PNG 字节。后台线程调用，失败返回 null。
     *
     * 收一张已解码的图而不是一个路径：同一张原图常常要压好几遍，读盘与解码只该做一次。
     *
     * 透明通道留不留，看这张图里有没有真的透明像素
     *
     * 截图没有透明像素，多一个通道只是让文件更大，而这条路上每个字节都要过网络；
     * 但表情几乎全是透明底的 PNG，一律按不透明编码的话，透明的地方会变成纯黑——
     * 玩家在表情页里看到的是对的（那条路保留 alpha），发出去却带一圈黑框。
     * 所以按图判，而不是按"这条路上的图应该长什么样"判。
     */
    public static Encoded encodePng(BufferedImage src, int maxSide) {
        try {
            BufferedImage scaled = scaleDown(src, maxSide);
            boolean transparent = hasTransparentPixel(scaled);

            BufferedImage out = new BufferedImage(scaled.getWidth(), scaled.getHeight(),
                    transparent ? BufferedImage.TYPE_INT_ARGB : BufferedImage.TYPE_INT_RGB);
            Graphics2D g2 = out.createGraphics();
            // Src 而不是默认的 SrcOver：要的是"照抄这张图"，不是把它合成到一张空画布上
            if (transparent) g2.setComposite(AlphaComposite.Src);
            g2.drawImage(scaled, 0, 0, null);
            g2.dispose();

            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            if (!ImageIO.write(out, "png", bytes)) return null;

            return new Encoded(bytes.toByteArray(), out.getWidth(), out.getHeight(), 1, 0);
        } catch (IOException | RuntimeException e) {
            MCphone.LOGGER.warn("[MCphone] 图片压缩失败: {}", e.getMessage());
            return null;
        } catch (OutOfMemoryError e) {
            MCphone.LOGGER.warn("[MCphone] 图片过大，内存不足");
            return null;
        }
    }

    /**
     * 这张图里有没有真的透明像素。
     *
     * 只问 ColorModel.hasAlpha() 不够：一张存成 ARGB 的图完全可能每个像素都是不透明的
     * （相机拍的照片就是），那样白留一个通道。所以有通道时再逐像素看一眼——这里看的是
     * 已经缩到 384 以内的图，十几万个像素，几毫秒的事。
     */
    private static boolean hasTransparentPixel(BufferedImage image) {
        if (!image.getColorModel().hasAlpha()) return false;

        for (int y = 0; y < image.getHeight(); y++) {
            for (int x = 0; x < image.getWidth(); x++) {
                if ((image.getRGB(x, y) >>> 24) != 0xFF) return true;
            }
        }
        return false;
    }

    /**
     * 从一张网格图里裁出左上角那一格，重新编成 PNG。裁不出来返回 null。后台线程调用。
     *
     * 「保存到相册」用：动图收到的是所有帧拼成的雪碧图，原样存进相册就是一张莫名其妙的
     * 九宫格。相册里该躺一张能看的图，所以存第一帧。
     */
    public static byte[] cropCell(byte[] png, int cols, int rows) {
        if (png == null || cols <= 0 || rows <= 0) return null;

        try (InputStream in = new ByteArrayInputStream(png)) {
            BufferedImage sheet = ImageIO.read(in);
            if (sheet == null) return null;

            int w = sheet.getWidth() / cols;
            int h = sheet.getHeight() / rows;
            if (w <= 0 || h <= 0) return null;

            // maxSide 给足，这一步只裁不缩
            Encoded cell = encodePng(sheet.getSubimage(0, 0, w, h), Math.max(w, h));
            return cell == null ? null : cell.png();
        } catch (IOException | RuntimeException e) {
            MCphone.LOGGER.warn("[MCphone] 裁帧失败: {}", e.getMessage());
            return null;
        } catch (OutOfMemoryError e) {
            MCphone.LOGGER.warn("[MCphone] 裁帧时内存不足");
            return null;
        }
    }

    /** 在渲染线程接管像素。上传失败时也由这里释放，调用方无需再次关闭。 */
    public static Texture upload(NativeImage image, String namePrefix) {
        DynamicTexture texture = null;
        try {
            var location = ResourceIds.create(MCphone.MODID, namePrefix + (textureSeq++));
            var result = new Texture(location, image.getWidth(), image.getHeight());
            texture = new DynamicTexture(image);
            Minecraft.getInstance().getTextureManager().register(location, texture);
            return result;
        } catch (RuntimeException | Error e) {
            if (texture == null) image.close();
            else texture.close();
            throw e;
        }
    }

    /** 归还显存。贴图不再显示时必须调，否则它会一直留在 TextureManager 里 */
    public static void release(Texture texture) {
        if (texture != null) {
            Minecraft.getInstance().getTextureManager().release(texture.location());
        }
    }

    private static NativeImage scaleToNative(BufferedImage src, int maxSide, String what) {
        if (src == null) {
            MCphone.LOGGER.warn("[MCphone] 无法识别的图片: {}", what);
            return null;
        }
        return toNative(scaleDown(src, maxSide));
    }

    /** 两层非预乘 ARGB 的 source-over 合成。 */
    public static int over(int front, int back) {
        int alpha = front >>> 24;
        if (alpha == 0) return back;
        if (alpha == 255 || (back >>> 24) == 0) return front;
        int a = alpha * 255, b = (back >>> 24) * (255 - alpha);
        int sum = a + b;
        int result = ((sum + 127) / 255) << 24;
        for (int shift = 0; shift < 24; shift += 8) {
            int channel = ((front >> shift & 255) * a + (back >> shift & 255) * b + sum / 2) / sum;
            result |= channel << shift;
        }
        return result;
    }

    /** 给模糊层补色。取各采样格中心，避免首次点按时启动 Java2D 绘图环境。 */
    public static BufferedImage sampleBackground(BufferedImage source, int width, int height, int background) {
        var result = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        int sw = source == null ? 0 : source.getWidth(), sh = source == null ? 0 : source.getHeight();
        for (int y = 0; y < height; y++) {
            int sy = (2 * y + 1) * sh / (2 * height);
            for (int x = 0; x < width; x++) {
                int sx = (2 * x + 1) * sw / (2 * width);
                int color = source == null ? background : over(source.getRGB(sx, sy), background);
                result.setRGB(x, y, color);
            }
        }
        return result;
    }

    /** ARGB → ABGR。调用方负责关闭返回值，或将它交给 upload。 */
    public static NativeImage toNative(BufferedImage src) {
        int w = src.getWidth();
        int h = src.getHeight();

        NativeImage out = new NativeImage(w, h, false);
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int argb = src.getRGB(x, y);
                int a = (argb >> 24) & 0xFF;
                int r = (argb >> 16) & 0xFF;
                int g = (argb >> 8) & 0xFF;
                int b = argb & 0xFF;
                out.setPixelRGBA(x, y, (a << 24) | (b << 16) | (g << 8) | r);
            }
        }
        return out;
    }

    /**
     * 等比缩小到长边不超过 maxSide。
     *
     * 逐次减半而不是一步到位：从 1920 直接 bilinear 缩到 96，每个目标像素只采样了源图
     * 2×2 的范围，等于把 99% 的像素直接扔掉，结果全是噪点。每次只缩一半则相邻两级的
     * 2×2 采样恰好覆盖全部像素，等效于逐级均值，缩略图就干净了。
     */
    public static BufferedImage scaleDown(BufferedImage src, int maxSide) {
        int w = src.getWidth();
        int h = src.getHeight();
        if (w <= maxSide && h <= maxSide) return src;

        // 目标尺寸：等比缩放，且至少 1 像素
        float ratio = (float) maxSide / Math.max(w, h);
        int targetW = Math.max(1, Math.round(w * ratio));
        int targetH = Math.max(1, Math.round(h * ratio));

        BufferedImage cur = src;
        int curW = w, curH = h;

        while (curW > targetW * 2 && curH > targetH * 2) {
            curW = Math.max(targetW, curW / 2);
            curH = Math.max(targetH, curH / 2);
            cur = redraw(cur, curW, curH);
        }
        return redraw(cur, targetW, targetH);
    }

    private static BufferedImage redraw(BufferedImage src, int w, int h) {
        BufferedImage dst = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g2 = dst.createGraphics();
        g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION,
                RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g2.setRenderingHint(RenderingHints.KEY_RENDERING,
                RenderingHints.VALUE_RENDER_QUALITY);
        g2.drawImage(src, 0, 0, w, h, null);
        g2.dispose();
        return dst;
    }
}
