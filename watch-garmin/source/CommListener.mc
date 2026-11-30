using Toybox.Communications as Comm;

// Delivery-status listener for transmit(). The real outcome comes back as a "result" phone message,
// so onComplete just means "handed to Garmin Connect"; onError means the BLE hop itself failed.
class CommListener extends Comm.ConnectionListener {

    var mView;

    function initialize(view) {
        Comm.ConnectionListener.initialize();
        mView = view;
    }

    function onComplete() {
    }

    function onError() {
        if (mView != null) {
            mView.onSendError();
        }
    }
}
