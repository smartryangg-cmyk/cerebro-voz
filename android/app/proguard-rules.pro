# Workers são criados por reflexão pelo WorkManager.
-keep class * extends androidx.work.ListenableWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}
-keep class app.cerebro.UploadWorker { *; }
