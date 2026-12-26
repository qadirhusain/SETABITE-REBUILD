package com.setabite.backend.hiring.service;

import com.setabite.backend.common.exception.ApiException;
import com.setabite.backend.hiring.entity.HireRequest;
import com.setabite.backend.hiring.enums.HireStatus;
import org.springframework.http.HttpStatus;

import java.time.Duration;
import java.util.EnumSet;
import java.util.Set;
import java.util.regex.Pattern;

public final class HiringRules {

    private HiringRules() {
    }

    public static final Duration RESPOND_WINDOW = Duration.ofHours(48);
    public static final Duration PAY_WINDOW = Duration.ofHours(24);
    /** Doosri city: accept ke baad admin ko travel kharcha daalne ka time. */
    public static final Duration TRAVEL_WINDOW = Duration.ofHours(48);
    public static final Duration REVIEW_WINDOW = Duration.ofDays(3);
    public static final int WEBSITE_DAYS = 15;

    /** Credit wapas dene wale status: inke videos "reserved" nahi gine jaate. */
    public static final Set<HireStatus> DEAD = EnumSet.of(HireStatus.REJECTED, HireStatus.TIMED_OUT, HireStatus.CANCELLED);

    /** Khuli requests: ek order + influencer par inme se sirf ek. */
    public static final Set<HireStatus> OPEN = EnumSet.of(HireStatus.REQUESTED, HireStatus.AWAITING_PAYMENT,
            HireStatus.ACCEPTED, HireStatus.DISPUTED);

    private static final Pattern DRIVE_URL = Pattern.compile(
            "^https://(drive|docs)\\.google\\.com/\\S+$", Pattern.CASE_INSENSITIVE);

    private static final Pattern REEL_URL = Pattern.compile(
            "^https://(www\\.)?instagram\\.com/(reel|reels)/[A-Za-z0-9_-]+/?(\\?\\S*)?$", Pattern.CASE_INSENSITIVE);

    /** 18% GST, paise mein, round half up. 200000 -> 236000. */
    public static long withGst(long basePaise) {
        return Math.floorDiv(basePaise * 118L + 50L, 100L);
    }

    /** Extra (GST se pehle). Doosri city mein travel tay nahi toh null. */
    public static Long extraBase(HireRequest r) {
        if (r.isOtherCity() && r.getTravelPaise() == null) {
            return null;
        }
        return r.getExtraPaise() + (r.getTravelPaise() == null ? 0L : r.getTravelPaise());
    }

    public static Long extraPayable(HireRequest r) {
        Long base = extraBase(r);
        return base == null ? null : withGst(base);
    }

    public static String driveUrl(String value, String label) {
        String v = value == null ? null : value.trim();
        if (v == null || v.isEmpty()) {
            return null;
        }
        if (v.length() > 500 || !DRIVE_URL.matcher(v).matches()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_DRIVE_URL",
                    label + " Google Drive ka link hona chahiye (https://drive.google.com/...)");
        }
        return v;
    }

    public static String reelUrl(String value) {
        String v = value == null ? "" : value.trim();
        if (v.length() > 300 || !REEL_URL.matcher(v).matches()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_REEL_URL",
                    "Instagram reel ka link do (instagram.com/reel/...)");
        }
        return v;
    }

    public static String clean(String s) {
        if (s == null) {
            return null;
        }
        String t = s.trim();
        return t.isEmpty() ? null : t;
    }
}