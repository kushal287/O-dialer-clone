package com.kushal.odialer.call;

import android.net.Uri;
import android.telecom.Call;
import android.telecom.CallScreeningService;
import android.telecom.TelecomManager;
import android.text.TextUtils;

import com.kushal.odialer.data.ContactsRepo;
import com.kushal.odialer.util.Prefs;

/** Rejects private/hidden and unknown callers when the user enabled it in settings. */
public class ODScreeningService extends CallScreeningService {
    @Override
    public void onScreenCall(Call.Details details) {
        boolean incoming = details.getCallDirection() == Call.Details.DIRECTION_INCOMING;
        boolean block = false;
        if (incoming) {
            Uri h = details.getHandle();
            String number = h == null ? null : h.getSchemeSpecificPart();
            int pres = details.getHandlePresentation();
            boolean hidden = TextUtils.isEmpty(number) || pres == TelecomManager.PRESENTATION_RESTRICTED
                    || pres == TelecomManager.PRESENTATION_UNKNOWN;
            if (hidden && Prefs.blockPrivate(this)) block = true;
            else if (!hidden && Prefs.blockUnknown(this) && ContactsRepo.lookup(this, number) == null) block = true;
        }
        CallResponse.Builder r = new CallResponse.Builder();
        if (block) {
            r.setDisallowCall(true).setRejectCall(true).setSkipCallLog(false).setSkipNotification(true);
        }
        respondToCall(details, r.build());
    }
}
