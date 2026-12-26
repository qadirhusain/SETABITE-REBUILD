package com.setabite.backend.common.util;

import com.setabite.backend.common.exception.ApiException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageReadParam;
import javax.imageio.ImageReader;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageInputStream;
import javax.imageio.stream.ImageOutputStream;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Iterator;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

@Component
public class ImageProcessor {

    private static final int MIN_SIDE = 300;
    private static final int MAX_OUT_SIDE = 1080;
    private static final int MAX_IN_SIDE = 10_000;
    private static final long MAX_PIXELS = 25_000_000L;

    private static final int SHOP_MIN_LONG_SIDE = 1200;
    private static final int SHOP_MIN_SHORT_SIDE = 600;
    private static final int SHOP_MAX_OUT_SIDE = 2000;
    private static final int SHOP_THUMB_SIDE = 400;

    private static final int LOGO_MIN_LONG_SIDE = 300;
    private static final int LOGO_MIN_SHORT_SIDE = 80;
    private static final int LOGO_MAX_OUT_SIDE = 1024;

    // 25 MP photo memory mein ~100 MB leti hai: ek saath do se zyada nahi
    private static final Semaphore DECODE_SLOTS = new Semaphore(2, true);
    private static final long DECODE_WAIT_SECONDS = 30;

    public record Processed(byte[] data, String contentType) {
    }

    public record ShopPhotoResult(byte[] full, byte[] thumb, int width, int height) {
    }

    public Processed profilePhoto(byte[] in) {
        return withSlot(() -> {
            BufferedImage img = decode(in, MIN_SIDE, MIN_SIDE, MAX_OUT_SIDE, "Photo kam se kam " + MIN_SIDE
                    + " px chaudi aur lambi honi chahiye");
            BufferedImage out = orient(scaleToFit(img, MAX_OUT_SIDE, false), exifOrientation(in));
            return new Processed(toJpeg(out, 0.85f), "image/jpeg");
        });
    }

    public ShopPhotoResult shopPhoto(byte[] in) {
        return withSlot(() -> {
            BufferedImage img = decode(in, SHOP_MIN_LONG_SIDE, SHOP_MIN_SHORT_SIDE, SHOP_MAX_OUT_SIDE,
                    "Photo kam se kam " + SHOP_MIN_LONG_SIDE + " px lambi (aur " + SHOP_MIN_SHORT_SIDE
                            + " px chaudi) honi chahiye. Behtar quality ki photo lo");
            BufferedImage full = orient(scaleToFit(img, SHOP_MAX_OUT_SIDE, false), exifOrientation(in));
            BufferedImage thumb = scaleToFit(full, SHOP_THUMB_SIDE, false);
            return new ShopPhotoResult(toJpeg(full, 0.88f), toJpeg(thumb, 0.8f), full.getWidth(), full.getHeight());
        });
    }

    /** Logo PNG hi rehta hai taaki transparent background bacha rahe. */
    public Processed logo(byte[] in) {
        return withSlot(() -> {
            BufferedImage img = decode(in, LOGO_MIN_LONG_SIDE, LOGO_MIN_SHORT_SIDE, LOGO_MAX_OUT_SIDE,
                    "Logo kam se kam " + LOGO_MIN_LONG_SIDE + " px lamba (aur " + LOGO_MIN_SHORT_SIDE
                            + " px chauda) hona chahiye");
            BufferedImage out = orient(scaleToFit(img, LOGO_MAX_OUT_SIDE, true), exifOrientation(in));
            return new Processed(toPng(out), "image/png");
        });
    }

    private <T> T withSlot(Supplier<T> work) {
        boolean acquired;
        try {
            acquired = DECODE_SLOTS.tryAcquire(DECODE_WAIT_SECONDS, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            acquired = false;
        }
        if (!acquired) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "SERVER_BUSY",
                    "Server abhi busy hai, thodi der baad photo upload karo");
        }
        try {
            return work.get();
        } finally {
            DECODE_SLOTS.release();
        }
    }

    public void verifyDecodable(byte[] in) {
        if (!isJpeg(in) && !isPng(in)) {
            throw bad("UNSUPPORTED_IMAGE", "Yeh file image nahi lag rahi");
        }
        requireComplete(in);
        try (ImageInputStream iis = ImageIO.createImageInputStream(new ByteArrayInputStream(in))) {
            Iterator<ImageReader> readers = ImageIO.getImageReaders(iis);
            if (!readers.hasNext()) {
                throw bad("UNSUPPORTED_IMAGE", "Yeh file image nahi lag rahi");
            }
            ImageReader reader = readers.next();
            try {
                reader.setInput(iis, true, true);
                int w = reader.getWidth(0);
                int h = reader.getHeight(0);
                if (w > MAX_IN_SIDE || h > MAX_IN_SIDE || (long) w * h > MAX_PIXELS) {
                    throw bad("IMAGE_TOO_LARGE", "Image ka size bahut bada hai");
                }
                if (Math.max(w, h) < MIN_SIDE) {
                    throw bad("IMAGE_TOO_SMALL", "Image bahut chhoti hai, padhne layak scan/photo upload karo");
                }
                ImageReadParam param = reader.getDefaultReadParam();
                param.setSourceSubsampling(4, 4, 0, 0);
                reader.read(0, param);
            } finally {
                reader.dispose();
            }
        } catch (IOException | RuntimeException e) {
            if (e instanceof ApiException api) {
                throw api;
            }
            throw bad("CORRUPT_IMAGE", "File kharab hai ya poori upload nahi hui. Dobara upload karo");
        }
    }

    public static boolean isJpeg(byte[] b) {
        return b.length > 3 && (b[0] & 0xFF) == 0xFF && (b[1] & 0xFF) == 0xD8 && (b[2] & 0xFF) == 0xFF;
    }

    public static boolean isPng(byte[] b) {
        return b.length > 8 && (b[0] & 0xFF) == 0x89 && b[1] == 'P' && b[2] == 'N' && b[3] == 'G';
    }

    public static boolean isPdf(byte[] b) {
        return b.length > 5 && b[0] == '%' && b[1] == 'P' && b[2] == 'D' && b[3] == 'F' && b[4] == '-';
    }

    static boolean jpegComplete(byte[] b) {
        int pos = 2;
        while (pos + 4 <= b.length) {
            if ((b[pos] & 0xFF) != 0xFF) {
                return false;
            }
            int marker = b[pos + 1] & 0xFF;
            if (marker == 0xFF) {
                pos++;
                continue;
            }
            if (marker == 0xD9) {
                return true;
            }
            if (marker == 0x01 || (marker >= 0xD0 && marker <= 0xD7)) {
                pos += 2;
                continue;
            }
            int len = ((b[pos + 2] & 0xFF) << 8) | (b[pos + 3] & 0xFF);
            if (len < 2) {
                return false;
            }
            pos += 2 + len;
            if (marker == 0xDA) {
                for (int i = pos; i + 1 < b.length; i++) {
                    if ((b[i] & 0xFF) == 0xFF && (b[i + 1] & 0xFF) == 0xD9) {
                        return true;
                    }
                }
                return false;
            }
        }
        return false;
    }

    static boolean pngComplete(byte[] b) {
        long pos = 8;
        while (pos + 12 <= b.length) {
            long n = u32(b, (int) pos, false);
            boolean iend = b[(int) pos + 4] == 'I' && b[(int) pos + 5] == 'E'
                    && b[(int) pos + 6] == 'N' && b[(int) pos + 7] == 'D';
            if (iend) {
                return true;
            }
            pos += 12 + n;
        }
        return false;
    }

    private void requireComplete(byte[] in) {
        if ((isJpeg(in) && !jpegComplete(in)) || (isPng(in) && !pngComplete(in))) {
            throw bad("CORRUPT_IMAGE", "Photo adhoori ya kharab hai (poori upload nahi hui). Dobara upload karo");
        }
    }

    public static boolean isHeic(byte[] b) {
        if (b.length < 12 || b[4] != 'f' || b[5] != 't' || b[6] != 'y' || b[7] != 'p') {
            return false;
        }
        String brand = new String(b, 8, 4, java.nio.charset.StandardCharsets.ISO_8859_1);
        return brand.equals("heic") || brand.equals("heix") || brand.equals("hevc") || brand.equals("hevx")
                || brand.equals("mif1") || brand.equals("msf1") || brand.equals("heim") || brand.equals("heis");
    }

    public static boolean isWebp(byte[] b) {
        return b.length > 12 && b[0] == 'R' && b[1] == 'I' && b[2] == 'F' && b[3] == 'F'
                && b[8] == 'W' && b[9] == 'E' && b[10] == 'B' && b[11] == 'P';
    }

    // ---------- internals ----------

    private BufferedImage decode(byte[] in, int minLongSide, int minShortSide, int targetSide,
                                 String tooSmallMessage) {
        if (isHeic(in)) {
            throw bad("HEIC_NOT_SUPPORTED", "HEIC photo supported nahi hai. Phone ki setting mein 'Most Compatible' "
                    + "ya photo ko JPG mein badal kar upload karo");
        }
        if (isWebp(in)) {
            throw bad("WEBP_NOT_SUPPORTED", "WebP photo supported nahi hai, JPG ya PNG mein badal kar upload karo");
        }
        if (!isJpeg(in) && !isPng(in)) {
            throw bad("UNSUPPORTED_IMAGE", "Sirf JPG ya PNG photo upload karo");
        }
        requireComplete(in);
        try (ImageInputStream iis = ImageIO.createImageInputStream(new ByteArrayInputStream(in))) {
            Iterator<ImageReader> readers = ImageIO.getImageReaders(iis);
            if (!readers.hasNext()) {
                throw bad("UNSUPPORTED_IMAGE", "Yeh file photo nahi lag rahi");
            }
            ImageReader reader = readers.next();
            try {
                reader.setInput(iis, true, true);
                int w = reader.getWidth(0);
                int h = reader.getHeight(0);
                if (w > MAX_IN_SIDE || h > MAX_IN_SIDE || (long) w * h > MAX_PIXELS) {
                    throw bad("IMAGE_TOO_LARGE", "Photo ka size bahut bada hai");
                }
                if (Math.max(w, h) < minLongSide || Math.min(w, h) < minShortSide) {
                    throw bad("IMAGE_TOO_SMALL", tooSmallMessage);
                }
                // bahut badi photo ko padhte waqt hi chhota karo (output se 2x bada rakhte hain)
                ImageReadParam param = reader.getDefaultReadParam();
                int step = Math.max(1, Math.max(w, h) / (targetSide * 2));
                if (step > 1) {
                    param.setSourceSubsampling(step, step, 0, 0);
                }
                return reader.read(0, param);
            } finally {
                reader.dispose();
            }
        } catch (IOException | RuntimeException e) {
            if (e instanceof ApiException api) {
                throw api;
            }
            throw bad("UNSUPPORTED_IMAGE", "Photo padhi nahi ja saki (normal RGB JPG ya PNG use karo)");
        }
    }

    private BufferedImage scaleToFit(BufferedImage img, int maxSide, boolean keepAlpha) {
        int w = img.getWidth();
        int h = img.getHeight();
        double scale = Math.min(1.0, (double) maxSide / Math.max(w, h));
        int nw = Math.max(1, (int) Math.round(w * scale));
        int nh = Math.max(1, (int) Math.round(h * scale));

        boolean alpha = keepAlpha && img.getColorModel().hasAlpha();
        BufferedImage rgb = new BufferedImage(nw, nh,
                alpha ? BufferedImage.TYPE_INT_ARGB : BufferedImage.TYPE_INT_RGB);
        Graphics2D g = rgb.createGraphics();
        try {
            if (!alpha) {
                g.setColor(Color.WHITE);
                g.fillRect(0, 0, nw, nh);
            }
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            g.drawImage(img, 0, 0, nw, nh, null);
        } finally {
            g.dispose();
        }
        return rgb;
    }

    private BufferedImage orient(BufferedImage src, int orientation) {
        if (orientation <= 1 || orientation > 8) {
            return src;
        }
        int w = src.getWidth();
        int h = src.getHeight();
        AffineTransform t = switch (orientation) {
            case 2 -> new AffineTransform(-1, 0, 0, 1, w, 0);
            case 3 -> new AffineTransform(-1, 0, 0, -1, w, h);
            case 4 -> new AffineTransform(1, 0, 0, -1, 0, h);
            case 5 -> new AffineTransform(0, 1, 1, 0, 0, 0);
            case 6 -> new AffineTransform(0, 1, -1, 0, h, 0);
            case 7 -> new AffineTransform(0, -1, -1, 0, h, w);
            default -> new AffineTransform(0, -1, 1, 0, 0, w);
        };
        boolean swap = orientation >= 5;
        BufferedImage out = new BufferedImage(swap ? h : w, swap ? w : h, src.getType());
        Graphics2D g = out.createGraphics();
        try {
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g.drawImage(src, t, null);
        } finally {
            g.dispose();
        }
        return out;
    }

    static int exifOrientation(byte[] b) {
        if (isPng(b)) {
            return pngOrientation(b);
        }
        if (!isJpeg(b)) {
            return 1;
        }
        int pos = 2;
        while (pos + 4 <= b.length) {
            if ((b[pos] & 0xFF) != 0xFF) {
                return 1;
            }
            int marker = b[pos + 1] & 0xFF;
            if (marker == 0xFF) {
                pos++;
                continue;
            }
            if (marker == 0xDA || marker == 0xD9) {
                return 1;
            }
            if (marker == 0x01 || (marker >= 0xD0 && marker <= 0xD7)) {
                pos += 2;
                continue;
            }
            int len = ((b[pos + 2] & 0xFF) << 8) | (b[pos + 3] & 0xFF);
            if (len < 2) {
                return 1;
            }
            int segEnd = Math.min(b.length, pos + 2 + len);
            if (marker == 0xE1 && pos + 10 <= segEnd
                    && b[pos + 4] == 'E' && b[pos + 5] == 'x' && b[pos + 6] == 'i' && b[pos + 7] == 'f'
                    && b[pos + 8] == 0 && b[pos + 9] == 0) {
                return tiffOrientation(b, pos + 10, segEnd);
            }
            pos += 2 + len;
        }
        return 1;
    }

    // PNG mein orientation eXIf chunk mein hota hai (andar wahi TIFF format)
    private static int pngOrientation(byte[] b) {
        long pos = 8;
        while (pos + 12 <= b.length) {
            int at = (int) pos;
            long n = u32(b, at, false);
            if (b[at + 4] == 'e' && b[at + 5] == 'X' && b[at + 6] == 'I' && b[at + 7] == 'f') {
                return tiffOrientation(b, at + 8, (int) Math.min(b.length, pos + 8 + n));
            }
            pos += 12 + n;
        }
        return 1;
    }

    private static int tiffOrientation(byte[] b, int base, int end) {
        if (base + 8 > end) {
            return 1;
        }
        boolean little;
        if (b[base] == 'I' && b[base + 1] == 'I') {
            little = true;
        } else if (b[base] == 'M' && b[base + 1] == 'M') {
            little = false;
        } else {
            return 1;
        }
        if (u16(b, base + 2, little) != 42) {
            return 1;
        }
        long ifd = (long) base + u32(b, base + 4, little);
        if (ifd + 2 > end) {
            return 1;
        }
        int count = u16(b, (int) ifd, little);
        for (int i = 0; i < count; i++) {
            long entry = ifd + 2 + 12L * i;
            if (entry + 12 > end) {
                return 1;
            }
            if (u16(b, (int) entry, little) == 0x0112) {
                int v = u16(b, (int) entry + 8, little);
                return v >= 1 && v <= 8 ? v : 1;
            }
        }
        return 1;
    }

    private static int u16(byte[] b, int off, boolean little) {
        int a = b[off] & 0xFF;
        int c = b[off + 1] & 0xFF;
        return little ? (c << 8) | a : (a << 8) | c;
    }

    private static long u32(byte[] b, int off, boolean little) {
        long v = 0;
        for (int i = 0; i < 4; i++) {
            int x = b[off + (little ? 3 - i : i)] & 0xFF;
            v = (v << 8) | x;
        }
        return v;
    }

    private byte[] toJpeg(BufferedImage image, float quality) {
        ImageWriter writer = ImageIO.getImageWritersByFormatName("jpeg").next();
        try (ByteArrayOutputStream out = new ByteArrayOutputStream();
             ImageOutputStream ios = ImageIO.createImageOutputStream(out)) {
            ImageWriteParam param = writer.getDefaultWriteParam();
            param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
            param.setCompressionQuality(quality);
            writer.setOutput(ios);
            writer.write(null, new IIOImage(image, null, null), param);
            ios.flush();
            return out.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } finally {
            writer.dispose();
        }
    }

    private byte[] toPng(BufferedImage image) {
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            ImageIO.write(image, "png", out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private ApiException bad(String code, String message) {
        return new ApiException(HttpStatus.BAD_REQUEST, code, message);
    }
}