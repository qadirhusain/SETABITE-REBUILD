package com.setabite.backend.common.exception;

import org.springframework.http.HttpStatus;

import java.sql.SQLException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** DB constraint ke naam se saaf message. Naya constraint banao toh yahan bhi jodo. */
final class IntegrityErrors {

    record Result(HttpStatus status, String code, String message) {
    }

    private static final Map<String, Result> BY_CONSTRAINT = new LinkedHashMap<>();
    private static final Pattern QUOTED = Pattern.compile("\"([a-z0-9_]+)\"");

    static {
        add("uq_users_email", "EMAIL_TAKEN", "Yeh email pehle se registered hai");
        add("uq_users_google_sub", "GOOGLE_ALREADY_LINKED", "Yeh Google account kisi aur account se juda hai");
        add("uq_refresh_tokens_hash", "SESSION_CONFLICT", "Login session mein dikkat hui, dobara login karo");
        add("uq_email_otps_user_purpose", "OTP_CONFLICT", "OTP abhi bheja ja raha hai, ek minute baad try karo");
        add("uq_cities_state_name", "CITY_EXISTS", "Yeh city is state mein pehle se hai");
        add("uq_influencer_user", "PROFILE_EXISTS", "Influencer profile pehle se bani hui hai, page dobara kholo");
        add("uq_influencer_instagram_verified", "INSTAGRAM_TAKEN", "Yeh Instagram handle kisi aur verified profile ka hai");
        add("uq_reel_per_influencer", "REEL_EXISTS", "Yeh reel pehle se jodi hui hai");
        add("uq_shop_user", "PROFILE_EXISTS", "Shop profile pehle se bani hui hai, page dobara kholo");
        add("uq_shop_document_type", "DOCUMENT_EXISTS", "Is type ka document abhi upload hua hai, page dobara kholo");
        add("uq_shop_photo_hash", "DUPLICATE_PHOTO", "Yeh photo pehle se upload hai");
        add("uq_shop_board_photo", "BOARD_PHOTO_EXISTS", "Board wali photo pehle se hai, page dobara kholo");
        add("uq_plans_name", "PLAN_NAME_TAKEN", "Is naam ka plan pehle se hai");
        add("uq_plan_orders_pending", "ORDER_PENDING", "Is plan ka ek order payment ke liye pehle se pending hai");
        add("uq_hire_open_per_influencer", "DUPLICATE_OPEN_REQUEST", "Is influencer ko is plan mein pehle se ek request khuli hai");
        add("uq_order_service_type", "SERVICE_EXISTS", "Yeh service is order mein pehle se hai");
        add("uq_payment_open_plan", "PAYMENT_IN_PROGRESS", "Is order ka payment pehle se chalu hai, page dobara kholo");
        add("uq_payment_open_hire", "PAYMENT_IN_PROGRESS", "Is request ka payment pehle se chalu hai, page dobara kholo");
        add("payments_razorpay_order_id_key", "PAYMENT_DUPLICATE", "Yeh payment pehle se darj hai");
        add("payments_razorpay_payment_id_key", "PAYMENT_DUPLICATE", "Yeh payment pehle se darj hai");
        add("refunds_razorpay_refund_id_key", "REFUND_DUPLICATE", "Yeh refund pehle se darj hai");
        add("refunds_dedupe_key_key", "REFUND_DUPLICATE", "Yeh refund pehle se chalu hai");
        add("webhook_events_event_id_key", "EVENT_DUPLICATE", "Yeh event pehle process ho chuka hai");
        add("payouts_hire_request_id_key", "PAYOUT_EXISTS", "Is request ka payout pehle se bana hai");
        add("payouts_upi_reference_key", "UPI_REFERENCE_USED", "Yeh UPI reference number kisi aur payout par laga hai");
        add("invoices_payment_id_key", "INVOICE_EXISTS", "Is payment ka invoice pehle se bana hai");
        add("invoices_invoice_number_key", "INVOICE_NUMBER_CONFLICT", "Invoice number takra gaya, dobara try karo");
        add("credit_notes_refund_id_key", "CREDIT_NOTE_EXISTS", "Is refund ka credit note pehle se bana hai");
        add("credit_notes_number_key", "CREDIT_NOTE_NUMBER_CONFLICT", "Credit note number takra gaya, dobara try karo");
        add("chk_hire_video_count", "INVALID_VIDEO_COUNT", "Video count kam se kam 1 hona chahiye");
        add("chk_payment_amount", "INVALID_AMOUNT", "Amount 0 se zyada hona chahiye");
        add("chk_refund_amount", "INVALID_AMOUNT", "Refund amount 0 se zyada hona chahiye");
        add("chk_payment_target", "INVALID_PAYMENT", "Payment kis cheez ka hai yeh galat hai");
    }

    private IntegrityErrors() {
    }

    private static void add(String constraint, String code, String message) {
        BY_CONSTRAINT.put(constraint, new Result(HttpStatus.CONFLICT, code, message));
    }

    static Result describe(Throwable cause) {
        String text = cause.getMessage() == null ? "" : cause.getMessage();
        // Postgres message mein constraint ka naam quotes mein aata hai
        Matcher m = QUOTED.matcher(text);
        while (m.find()) {
            Result known = BY_CONSTRAINT.get(m.group(1));
            if (known != null) {
                return known;
            }
        }
        String state = cause instanceof SQLException sql && sql.getSQLState() != null ? sql.getSQLState() : "";
        return switch (state) {
            case "23505" -> new Result(HttpStatus.CONFLICT, "DUPLICATE", "Yeh detail pehle se maujood hai");
            case "23503" -> new Result(HttpStatus.CONFLICT, "IN_USE",
                    "Yeh record kisi aur cheez se juda hai ya ab maujood nahi. Page dobara kholo");
            case "23502" -> new Result(HttpStatus.BAD_REQUEST, "REQUIRED_MISSING", "Koi zaroori jankari khali hai");
            case "23514" -> new Result(HttpStatus.BAD_REQUEST, "INVALID_VALUE", "Koi value allowed limit ke bahar hai");
            case "22001" -> new Result(HttpStatus.BAD_REQUEST, "VALUE_TOO_LONG", "Koi text bahut lamba hai");
            case "22003" -> new Result(HttpStatus.BAD_REQUEST, "NUMBER_TOO_LARGE", "Koi number bahut bada hai");
            case "22021" -> new Result(HttpStatus.BAD_REQUEST, "INVALID_CHARACTERS", "Text mein galat characters hain");
            default -> new Result(HttpStatus.CONFLICT, "CONFLICT",
                    "Data conflict hua: kisi ne abhi badal diya ho sakta hai. Dobara try karo.");
        };
    }
}