package com.xx.blbl.platform;

import android.content.Context;

import com.xx.blbl.AppController;
import com.xx.blbl.R;
import com.xx.blbl.network.ApiFailure;

import java.io.IOException;

public final class RequestMessages {
    private RequestMessages() {}

    public static String error(Context context, Throwable failure) {
        if (failure instanceof ApiFailure) {
            int code = ((ApiFailure) failure).code;
            if (limited(failure))
                return context.getString(
                        AppController.state().signedIn
                                ? R.string.request_limited_message
                                : R.string.request_limited_signed_out,
                        code);
            if (code != Integer.MIN_VALUE) {
                return text(context, failure.getMessage()) + "（" + code + "）";
            }
        } else if (failure instanceof IOException) {
            return context.getString(R.string.no_connection);
        } else if (failure != null
                && ("No cookies".equals(failure.getMessage())
                        || "Missing bilibili csrf".equals(failure.getMessage()))) {
            return context.getString(R.string.need_sign_in);
        }
        return context.getString(R.string.net_error);
    }

    /** Bilibili turned the request away, which says nothing about the content itself. */
    public static boolean limited(Throwable failure) {
        if (!(failure instanceof ApiFailure)) return false;
        int code = ((ApiFailure) failure).code;
        return code == -351 || code == -352 || code == -412;
    }

    /** What Bilibili said, or a general sentence when it said nothing. */
    public static String text(Context context, String message) {
        return message == null || message.trim().isEmpty()
                ? context.getString(R.string.net_error)
                : message;
    }
}
