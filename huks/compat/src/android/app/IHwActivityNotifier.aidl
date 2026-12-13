package android.app;
import android.os.Bundle;

/** Stock HONOR callback ABI, shared with the unmodified camera framework. */
oneway interface IHwActivityNotifier {
    void call(in Bundle extras);
}
