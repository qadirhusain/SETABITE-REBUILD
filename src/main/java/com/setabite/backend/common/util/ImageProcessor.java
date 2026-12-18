package com.setabite.backend.common.util;

import com.setabite.backend.common.exception.ApiException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageInputStream;
import javax.imageio.stream.ImageOutputStream;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Iterator;

@Component
public class ImageProcessor {

    private static final int MIN_SIDE = 300;
    private static final int MAX_OUT_SIDE = 1080;
    private static final int MAX_IN_SIDE = 10_000;
    private static final long MAX_PIXELS = 40_000_000L;     // decompression bomb se bachav

    public record Processed(byte[] data, String contentType) {
    }

    /** Sirf asli JPG/PNG; re-encode hota hai, isliye EXIF (location waghera) hat jaata hai. */
    public Processed profilePhoto(byte[] in) {
        if (!isJpeg(in) && !isPng(in)) {
            throw bad("UNSUPPORTED_IMAGE", "Sirf JPG ya PNG photo upload karo (HEIC/WebP ho toh JPG mein badlo)");
        }
        BufferedImage img;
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
                if (Math.min(w, h) < MIN_SIDE) {
                    throw bad("IMAGE_TOO_SMALL", "Photo kam se kam " + MIN_SIDE + " px chaudi aur lambi honi chahiye");
                }
                img = reader.read(0);
            } finally {
                reader.dispose();
            }
        } catch (IOException | IllegalArgumentException e) {
            throw bad("UNSUPPORTED_IMAGE", "Photo padhi nahi ja saki (normal RGB JPG ya PNG use karo)");
        }

        int w = img.getWidth();
        int h = img.getHeight();
        double scale = Math.min(1.0, (double) MAX_OUT_SIDE / Math.max(w, h));
        int nw = (int) Math.round(w * scale);
        int nh = (int) Math.round(h * scale);

        BufferedImage rgb = new BufferedImage(nw, nh, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = rgb.createGraphics();
        try {
            g.setColor(Color.WHITE);                                  // PNG ki transparency ke neeche safed
            g.fillRect(0, 0, nw, nh);
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g.drawImage(img, 0, 0, nw, nh, null);
        } finally {
            g.dispose();
        }
        return new Processed(toJpeg(rgb), "image/jpeg");
    }

    private byte[] toJpeg(BufferedImage image) {
        ImageWriter writer = ImageIO.getImageWritersByFormatName("jpeg").next();
        try (ByteArrayOutputStream out = new ByteArrayOutputStream();
             ImageOutputStream ios = ImageIO.createImageOutputStream(out)) {
            ImageWriteParam param = writer.getDefaultWriteParam();
            param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
            param.setCompressionQuality(0.85f);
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

    private boolean isJpeg(byte[] b) {
        return b.length > 3 && (b[0] & 0xFF) == 0xFF && (b[1] & 0xFF) == 0xD8 && (b[2] & 0xFF) == 0xFF;
    }

    private boolean isPng(byte[] b) {
        return b.length > 8 && (b[0] & 0xFF) == 0x89 && b[1] == 'P' && b[2] == 'N' && b[3] == 'G';
    }

    private ApiException bad(String code, String message) {
        return new ApiException(HttpStatus.BAD_REQUEST, code, message);
    }
}