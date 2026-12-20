package com.setabite.backend.shop.service;

import com.setabite.backend.common.exception.ApiException;
import org.springframework.http.HttpStatus;

import java.net.URI;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

final class ShopValidators {

    static final List<String> CATEGORIES = List.of(
            "Restaurant / Cafe", "Bakery / Sweets", "Clothing & Fashion", "Jewellery", "Electronics & Mobiles",
            "Beauty & Salon", "Grocery & Supermarket", "Furniture & Home Decor", "Gym & Fitness",
            "Education & Coaching", "Medical & Pharmacy", "Automobile", "Real Estate", "Other");

    private static final Pattern GSTIN = Pattern.compile("^[0-9]{2}[A-Z]{5}[0-9]{4}[A-Z][1-9A-Z]Z[0-9A-Z]$");
    private static final Pattern DOC_NUMBER = Pattern.compile("^[A-Z0-9/\\-]{4,30}$");
    private static final String GSTIN_CHARS = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZ";

    private ShopValidators() {
    }

    static String gstin(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String g = raw.trim().toUpperCase(Locale.ROOT).replace(" ", "");
        if (!validGstin(g)) {
            throw bad("INVALID_GSTIN", "GSTIN galat hai (15 characters, jaise 27AAPFU0939F1ZV). Check karke dobara daalo");
        }
        return g;
    }

    static boolean validGstin(String g) {
        if (g == null || !GSTIN.matcher(g).matches()) {
            return false;
        }
        int sum = 0;
        for (int i = 0; i < 14; i++) {
            int value = GSTIN_CHARS.indexOf(g.charAt(i));
            int product = value * (i % 2 == 0 ? 1 : 2);
            sum += product / 36 + product % 36;
        }
        int check = (36 - (sum % 36)) % 36;
        return GSTIN_CHARS.charAt(check) == g.charAt(14);
    }

    static String documentNumber(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String n = raw.trim().toUpperCase(Locale.ROOT).replace(" ", "");
        if (!DOC_NUMBER.matcher(n).matches()) {
            throw bad("INVALID_DOCUMENT_NUMBER",
                    "Document number galat hai (4 se 30 characters: letters, numbers, - ya /)");
        }
        return n;
    }

    static String category(String raw) {
        String c = raw.trim();
        return CATEGORIES.stream().filter(x -> x.equalsIgnoreCase(c)).findFirst()
                .orElseThrow(() -> bad("INVALID_CATEGORY", "Category list se chuno"));
    }

    static String mapsUrl(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String s = raw.trim();
        URI uri;
        try {
            uri = URI.create(s);
        } catch (IllegalArgumentException e) {
            throw invalidMaps();
        }
        String host = uri.getHost() == null ? "" : uri.getHost().toLowerCase(Locale.ROOT);
        boolean ok = isOk(uri, host);
        if (!ok) {
            throw invalidMaps();
        }
        return s;
    }

    private static boolean isOk(URI uri, String host) {
        String path = uri.getPath() == null ? "" : uri.getPath();
        boolean https = "https".equalsIgnoreCase(uri.getScheme());
        boolean googleHost = host.equals("google.com") || host.equals("www.google.com")
                || host.equals("google.co.in") || host.equals("www.google.co.in");
        boolean ok = https && uri.getUserInfo() == null && (
                host.equals("maps.app.goo.gl") || host.equals("g.page") || host.equals("maps.google.com")
                        || (googleHost && path.startsWith("/maps"))
                        || (host.equals("goo.gl") && path.startsWith("/maps")));
        return ok;
    }

    static String clean(String s) {
        return s == null ? null : s.trim().replaceAll("\\s+", " ");
    }

    private static ApiException invalidMaps() {
        return bad("INVALID_MAPS_LINK", "Sirf Google Maps ka link do (Google Maps mein shop kholkar 'Share' se copy karo)");
    }

    private static ApiException bad(String code, String message) {
        return new ApiException(HttpStatus.BAD_REQUEST, code, message);
    }
}