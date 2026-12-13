# HNAAP touch sampling

The native service uses `vendor.honor.hardware.aptouch.IAptouch/default`, AIDL
transaction 1 (ExecuteCommand). `force_scanmode` takes `freq:-1+rate:<index>`;
`force_scanmode auto` releases the forced mode. The TP HAL's scenario IDs are
not AFE mode indices and must not be used to infer actual scan rates.

The device configuration is gated to H217BO1110/1.8.0. Verified AFE indices are
120:0, 480:1, 240:2, 90:3, 144:4. Manual requests are accepted only after the
`status` scanmode field reports the selected Hz. Real finger input at 480 Hz
measured a median event interval of 2.097 ms (~477 Hz); this does not establish
end-to-end UI latency. The final service's lifecycle still needs phone testing.

`persist.sys.touch_sampling_rate`: desired Hz, 0 for automatic.
`sys.touch_sampling.{rates,applied,current,status}`: capabilities and feedback.
Manual mode checks hardware state, reapplies after panel resume or OEM reset,
and avoids writes while the controller reports it is asleep. Automatic mode
releases control and does not continuously poll. No wakelock is held.

Settings visibility is enabled only by HonorTouchSamplingOverlay. Only the
native backend has access to the OEM Aptouch Binder service; Settings communicates
through dedicated properties. Unknown firmware is refused rather than guessed.
