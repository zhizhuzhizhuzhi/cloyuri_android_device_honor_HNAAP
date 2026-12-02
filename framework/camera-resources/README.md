# Original HONOR animation resources

The original camera's HwViewPager calls AnimSceneEx. AnimSceneManager's static
initializer reads arrays `0x0204000e` and `0x02040009` using Resources.getSystem().
The original package-0x02 table is shipped as
`/system_ext/etc/honor-camera/honor-framework-res.apk`, but AOSP system resources
have no HONOR package. Camera-context asset injection alone cannot satisfy this
caller.

HonorCameraResources loads that original APK into an independent AssetManager.
Only the two Resources.getSystem() calls in the OEM AnimSceneManager are redirected
to it. Original array IDs, parser, product/default/user priorities, and all other
animation methods remain intact. No replacement array values or global resource
changes are introduced. An APK loading failure still raises NotFoundException.

The fully reassembled original classes.dex is a regeneration input at
vendor/honor/HNAAP/proprietary/camera/honor-animation-resources.dex. The normal
patch-camera-framework.py includes it alongside the existing optional OEM window
adaptations. Source APK and remaining original jar dex entries are preserved.

To regenerate, use tools/CameraSmali.java with Apktool 2.9.3 on its classpath:
disassemble original classes.dex; change exactly the two loader call targets in
android/content/res/AnimSceneManager.smali; add HonorCameraResources.smali;
assemble the entire dex. Reassemble the entire dex rather than removing a raw
class_def: ART rejects orphan class-data items. No experimental raw-removal jar
is a deliverable.

Runtime evidence: artifacts/camera-framework-test/resource-complete-runtime-probe.txt
(initializer passes and both arrays resolve) and after-resource-fix-launch.txt
(actual original camera reaches device-open callback beyond HwViewPager).
The probe runs outside the camera app; actual preview/capture requires separate
app verification. Live camera shared jar has a temporary file bind. No partition
or boot-slot write is needed for that test.
