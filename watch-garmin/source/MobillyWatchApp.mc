using Toybox.Application as App;
using Toybox.WatchUi as Ui;

// Entry point. Holds nothing itself — the view owns state + phone messaging.
class MobillyWatchApp extends App.AppBase {

    function initialize() {
        App.AppBase.initialize();
    }

    function onStart(state) {
    }

    function onStop(state) {
    }

    // Return the first (and only) view plus its input delegate.
    function getInitialView() {
        var view = new MobillyView();
        var delegate = new MobillyDelegate(view);
        return [ view, delegate ];
    }
}
