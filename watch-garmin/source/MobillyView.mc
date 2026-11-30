using Toybox.WatchUi as Ui;
using Toybox.Graphics as Gfx;
using Toybox.Communications as Comm;
using Toybox.Attention;
using Toybox.Lang;

// The single screen. Shows the armed ticket + selected vehicle code, lets you scroll a fallback
// list of recent codes, and fires "activate" to the phone. All secrets/tokens live on the phone;
// this view only ever sends a code string and shows the phone's reply.
class MobillyView extends Ui.View {

    hidden var mTicket;         // ticket name from the phone (display only)
    hidden var mReady;          // phone has an active Mobilly ticket to register against
    hidden var mCodes as Lang.Array;  // armed code first, then recent codes
    hidden var mIndex;    // selected index into mCodes
    hidden var mStatus;   // bottom status line (Latin only — device fonts lack Cyrillic)
    hidden var mBusy;     // an activate is in flight

    function initialize() {
        Ui.View.initialize();
        mTicket = "";
        mReady = false;
        mCodes = [];
        mIndex = 0;
        mStatus = "Connecting...";
        mBusy = false;
    }

    function onLayout(dc) {
    }

    // Register for phone messages only while visible, then ask the phone for the current state.
    function onShow() {
        Comm.registerForPhoneAppMessages(method(:onPhone));
        requestState();
    }

    function onHide() {
        Comm.registerForPhoneAppMessages(null);
    }

    // ---- Phone messaging -----------------------------------------------------------------------

    function requestState() {
        mStatus = "Syncing...";
        Ui.requestUpdate();
        Comm.transmit({ "type" => "hello" }, {}, new CommListener(self));
    }

    function onPhone(msg as Comm.PhoneAppMessage) as Void {
        var raw = msg.data;
        if (raw == null) {
            return;
        }
        var data = raw as Lang.Dictionary;
        var type = data["type"];
        if (type == null) {
            return;
        }
        if (type.equals("state")) {
            applyState(data);
        } else if (type.equals("result")) {
            mBusy = false;
            var ok = (data["ok"] == true);
            var message = data["message"];
            mStatus = (message != null) ? message : (ok ? "Done" : "Error");
            vibrate(ok);
            Ui.requestUpdate();
        }
    }

    function applyState(data as Lang.Dictionary) as Void {
        mReady = (data["ready"] == true);
        var ticket = data["ticket"];
        mTicket = (ticket != null) ? ticket : "";

        var list = [] as Lang.Array;
        var armed = data["armedCode"];
        if (armed != null && !armed.equals("")) {
            list.add(armed);
        }
        var recent = data["recent"] as Lang.Array;
        if (recent != null) {
            for (var i = 0; i < recent.size(); i++) {
                var c = recent[i];
                if (c != null && !c.equals("") && !listContains(list, c)) {
                    list.add(c);
                }
            }
        }
        mCodes = list;
        mIndex = 0;

        if (!mReady) {
            mStatus = "No Mobilly ticket";
        } else if (mCodes.size() == 0) {
            mStatus = "Enter code on phone";
        } else {
            mStatus = "Ready";
        }
        Ui.requestUpdate();
    }

    function onSendError() {
        mBusy = false;
        mStatus = "Phone unreachable";
        Ui.requestUpdate();
    }

    // ---- Actions (called by the delegate) ------------------------------------------------------

    function activate() {
        if (mBusy) {
            return;
        }
        if (!mReady) {
            mStatus = "No ticket";
            Ui.requestUpdate();
            return;
        }
        if (mCodes.size() == 0) {
            mStatus = "Enter code on phone";
            Ui.requestUpdate();
            return;
        }
        var code = mCodes[mIndex];
        mBusy = true;
        mStatus = "Activating...";
        Ui.requestUpdate();
        Comm.transmit({ "type" => "activate", "code" => code }, {}, new CommListener(self));
    }

    function next() {
        if (mCodes.size() <= 1) {
            return;
        }
        mIndex = (mIndex + 1) % mCodes.size();
        Ui.requestUpdate();
    }

    function previous() {
        if (mCodes.size() <= 1) {
            return;
        }
        mIndex = (mIndex - 1 + mCodes.size()) % mCodes.size();
        Ui.requestUpdate();
    }

    function refresh() {
        requestState();
    }

    // ---- Helpers -------------------------------------------------------------------------------

    hidden function listContains(arr as Lang.Array, val) {
        for (var i = 0; i < arr.size(); i++) {
            if (arr[i].equals(val)) {
                return true;
            }
        }
        return false;
    }

    // Char-comparison-free digit check (avoids Monkey C Char pitfalls across SDK versions).
    hidden function isAllDigits(s) {
        var n = s.length();
        if (n == 0) {
            return false;
        }
        var digits = "0123456789";
        for (var i = 0; i < n; i++) {
            if (digits.find(s.substring(i, i + 1)) == null) {
                return false;
            }
        }
        return true;
    }

    hidden function vibrate(ok) {
        if (Attention has :vibrate) {
            var pattern;
            if (ok) {
                pattern = [ new Attention.VibeProfile(75, 350) ];
            } else {
                pattern = [
                    new Attention.VibeProfile(50, 150),
                    new Attention.VibeProfile(0, 100),
                    new Attention.VibeProfile(50, 150)
                ];
            }
            Attention.vibrate(pattern);
        }
    }

    // ---- Drawing -------------------------------------------------------------------------------

    function onUpdate(dc) {
        dc.setColor(Gfx.COLOR_BLACK, Gfx.COLOR_BLACK);
        dc.clear();

        var w = dc.getWidth();
        var h = dc.getHeight();
        var cx = w / 2;

        // Ticket name (top).
        dc.setColor(Gfx.COLOR_LT_GRAY, Gfx.COLOR_TRANSPARENT);
        dc.drawText(cx, h * 15 / 100, Gfx.FONT_TINY,
            mTicket.equals("") ? "Mobilly" : mTicket, Gfx.TEXT_JUSTIFY_CENTER);

        // Selected vehicle code (center, large). The number font only renders digits, so fall back
        // to a text font for alphanumeric codes.
        var code = (mCodes.size() > 0) ? mCodes[mIndex] : "----";
        var codeFont = isAllDigits(code) ? Gfx.FONT_NUMBER_MEDIUM : Gfx.FONT_LARGE;
        dc.setColor(mReady ? Gfx.COLOR_WHITE : Gfx.COLOR_DK_GRAY, Gfx.COLOR_TRANSPARENT);
        dc.drawText(cx, h * 42 / 100, codeFont, code,
            Gfx.TEXT_JUSTIFY_CENTER | Gfx.TEXT_JUSTIFY_VCENTER);

        // Position in the fallback list (only when more than one code).
        if (mCodes.size() > 1) {
            dc.setColor(Gfx.COLOR_LT_GRAY, Gfx.COLOR_TRANSPARENT);
            dc.drawText(cx, h * 60 / 100, Gfx.FONT_XTINY,
                (mIndex + 1).toString() + "/" + mCodes.size().toString(),
                Gfx.TEXT_JUSTIFY_CENTER);
        }

        // Status line (color-coded).
        var statusColor = Gfx.COLOR_RED;
        if (mBusy) {
            statusColor = Gfx.COLOR_YELLOW;
        } else if (mReady) {
            statusColor = Gfx.COLOR_GREEN;
        }
        dc.setColor(statusColor, Gfx.COLOR_TRANSPARENT);
        dc.drawText(cx, h * 76 / 100, Gfx.FONT_XTINY, mStatus, Gfx.TEXT_JUSTIFY_CENTER);

        // Hint.
        dc.setColor(Gfx.COLOR_DK_GRAY, Gfx.COLOR_TRANSPARENT);
        dc.drawText(cx, h * 89 / 100, Gfx.FONT_XTINY, "START = activate", Gfx.TEXT_JUSTIFY_CENTER);
    }
}
