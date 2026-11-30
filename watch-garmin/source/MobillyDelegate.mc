using Toybox.WatchUi as Ui;

// Maps physical behaviors to view actions so the same code works on button (FR 955) and
// touch (FR 965) watches:
//   START / center tap  -> activate the selected code
//   up / down / swipe    -> scroll the recent-code list
//   menu (long UP)       -> re-sync with the phone
class MobillyDelegate extends Ui.BehaviorDelegate {

    hidden var mView;

    function initialize(view) {
        Ui.BehaviorDelegate.initialize();
        mView = view;
    }

    function onSelect() {
        mView.activate();
        return true;
    }

    function onTap(evt) {
        mView.activate();
        return true;
    }

    function onNextPage() {
        mView.next();
        return true;
    }

    function onPreviousPage() {
        mView.previous();
        return true;
    }

    function onMenu() {
        mView.refresh();
        return true;
    }
}
