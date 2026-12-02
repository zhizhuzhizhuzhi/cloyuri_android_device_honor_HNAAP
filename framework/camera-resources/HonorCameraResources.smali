.class public final Lcom/hihonor/android/content/res/HonorCameraResources;
.super Ljava/lang/Object;

# Only the original camera shared-library's animation configuration calls this.
# Preserve the stock package-0x02 table and all OEM animation parsing logic.
.field private static sResources:Landroid/content/res/Resources;

.method public static declared-synchronized getResources()Landroid/content/res/Resources;
    .registers 6
    const-class v0, Lcom/hihonor/android/content/res/HonorCameraResources;
    monitor-enter v0
    :try_start
    sget-object v1, Lcom/hihonor/android/content/res/HonorCameraResources;->sResources:Landroid/content/res/Resources;
    if-nez v1, :ready
    new-instance v1, Landroid/content/res/AssetManager;
    invoke-direct {v1}, Landroid/content/res/AssetManager;-><init>()V
    const-string v2, "/system_ext/etc/honor-camera/honor-framework-res.apk"
    invoke-virtual {v1, v2}, Landroid/content/res/AssetManager;->addAssetPath(Ljava/lang/String;)I
    move-result v2
    if-nez v2, :loaded
    new-instance v1, Landroid/content/res/Resources$NotFoundException;
    const-string v2, "HONOR original camera resource package cannot be loaded"
    invoke-direct {v1, v2}, Landroid/content/res/Resources$NotFoundException;-><init>(Ljava/lang/String;)V
    throw v1
    :loaded
    invoke-static {}, Landroid/content/res/Resources;->getSystem()Landroid/content/res/Resources;
    move-result-object v2
    invoke-virtual {v2}, Landroid/content/res/Resources;->getDisplayMetrics()Landroid/util/DisplayMetrics;
    move-result-object v3
    invoke-virtual {v2}, Landroid/content/res/Resources;->getConfiguration()Landroid/content/res/Configuration;
    move-result-object v4
    new-instance v2, Landroid/content/res/Resources;
    invoke-direct {v2, v1, v3, v4}, Landroid/content/res/Resources;-><init>(Landroid/content/res/AssetManager;Landroid/util/DisplayMetrics;Landroid/content/res/Configuration;)V
    sput-object v2, Lcom/hihonor/android/content/res/HonorCameraResources;->sResources:Landroid/content/res/Resources;
    move-object v1, v2
    :ready
    monitor-exit v0
    return-object v1
    :try_end
    .catchall {:try_start .. :try_end} :failed
    :failed
    move-exception v1
    monitor-exit v0
    throw v1
.end method
