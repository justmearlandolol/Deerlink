package com.deerlink.app;

import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.media.*;
import android.os.*;
import android.provider.Settings;
import java.util.List;

/** Foreground observation only: never records sound or invokes hidden Bluetooth APIs. */
public final class MonitorService extends Service {
    static final String PREFS="deerlink", UPDATE="com.deerlink.app.UPDATE";
    static final String STOP="com.deerlink.app.STOP", YES="com.deerlink.app.YES", NO="com.deerlink.app.NO", TICK="com.deerlink.app.TICK";
    static final String MONITOR_CHANNEL="monitor", ALERT_CHANNEL="confirmation";
    private static final int SERVICE_ID=1, ALERT_ID=2, FAILURE_ID=3;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private AudioManager audio;
    private int phase=Core.OFF;
    private long since;
    private int deviceId=-1;
    private String deviceName="";
    private final AudioDeviceCallback devices = new AudioDeviceCallback() {
        @Override public void onAudioDevicesAdded(AudioDeviceInfo[] added) { observe(0); }
        @Override public void onAudioDevicesRemoved(AudioDeviceInfo[] removed) { observe(0); }
    };
    private final AudioManager.AudioPlaybackCallback playback = new AudioManager.AudioPlaybackCallback() {
        @Override public void onPlaybackConfigChanged(List<AudioPlaybackConfiguration> configs) { observe(0); }
    };
    @Override public void onCreate() {
        super.onCreate();
        audio=(AudioManager)getSystemService(AUDIO_SERVICE);
        channels();
        cancelAlert();
        getSystemService(NotificationManager.class).cancel(FAILURE_ID);
        // A process restart loses observation continuity. Start a new interval, not an old deadline.
        getSharedPreferences(PREFS,MODE_PRIVATE).edit().putInt("phase",Core.OFF).apply();
    }
    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        String action=intent == null ? null : intent.getAction();
        if (STOP.equals(action)) { stopMonitoring(); return START_NOT_STICKY; }
        if (!getSharedPreferences(PREFS,MODE_PRIVATE).getBoolean("enabled",false) || !hasBluetoothPermission() || !notificationsAvailable()) {
            stopMonitoring(); return START_NOT_STICKY;
        }
        // Must promote immediately, before any potentially expensive work.
        startForeground(SERVICE_ID, foreground());
        if (!registered) {
            registered=true;
            audio.registerAudioDeviceCallback(devices,handler);
            audio.registerAudioPlaybackCallback(playback,handler);
        }
        int choice=MonitorPolicy.action(phase,since,intent==null?-1:intent.getLongExtra("since",-1),YES.equals(action),NO.equals(action));
        observe(choice);
        return START_STICKY;
    }
    private boolean registered=false;
    private boolean hasBluetoothPermission() {
        return Build.VERSION.SDK_INT < 31 || checkSelfPermission(android.Manifest.permission.BLUETOOTH_CONNECT)==PackageManager.PERMISSION_GRANTED;
    }
    private boolean notificationsAvailable() {
        NotificationManager nm=getSystemService(NotificationManager.class);
        if (!nm.areNotificationsEnabled()) return false;
        NotificationChannel monitor=nm.getNotificationChannel(MONITOR_CHANNEL);
        NotificationChannel alerts=nm.getNotificationChannel(ALERT_CHANNEL);
        return monitor!=null && alerts!=null && monitor.getImportance()!=NotificationManager.IMPORTANCE_NONE
                && alerts.getImportance()!=NotificationManager.IMPORTANCE_NONE;
    }
    private void observe(int action) {
        if (!registered) return;
        if (!hasBluetoothPermission() || !notificationsAvailable()) { stopMonitoring(); return; }
        AudioDeviceInfo found=null;
        for (AudioDeviceInfo d: audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS)) {
            int t=d.getType();
            if (t==AudioDeviceInfo.TYPE_BLUETOOTH_A2DP || t==AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
                (Build.VERSION.SDK_INT>=31 && (t==AudioDeviceInfo.TYPE_BLE_HEADSET || t==AudioDeviceInfo.TYPE_BLE_SPEAKER || t==AudioDeviceInfo.TYPE_HEARING_AID))) { found=d; break; }
        }
        int newId=found==null?-1:found.getId();
        if (newId!=deviceId) { deviceId=newId; phase=Core.OFF; cancelAlert(); }
        deviceName=found==null?"":found.getProductName().toString();
        // The public API does not reliably reveal other apps' output routes. Any active playback
        // conservatively resets the timer, even when it might be routed elsewhere.
        boolean playing=MonitorPolicy.playbackActive(audio.getActivePlaybackConfigurations().size());
        long now=SystemClock.elapsedRealtime();
        int old=phase;
        long result=Core.step(phase,since,now,true,found!=null,playing,action,timeout(),60000);
        phase=Core.phase(result); since=Core.since(result);
        if (old==Core.WAITING && phase!=Core.WAITING) cancelAlert();
        if (phase==Core.WAITING && old!=Core.WAITING) confirm();
        if (phase==Core.MANUAL && old!=Core.MANUAL) failure();
        getSharedPreferences(PREFS,MODE_PRIVATE).edit().putInt("phase",phase).putLong("since",since)
            .putString("device",deviceName).putInt("boot",Settings.Global.getInt(getContentResolver(),Settings.Global.BOOT_COUNT,-1)).apply();
        getSystemService(NotificationManager.class).notify(SERVICE_ID,foreground());
        sendBroadcast(new Intent(UPDATE).setPackage(getPackageName()));
        schedule(now);
    }
    private long timeout() { return getSharedPreferences(PREFS,MODE_PRIVATE).getInt("timeout",20)*60000L; }
    private void schedule(long now) {
        AlarmManager alarms=(AlarmManager)getSystemService(ALARM_SERVICE);
        PendingIntent tick=PendingIntent.getService(this,4,new Intent(this,MonitorService.class).setAction(TICK),PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
        alarms.cancel(tick);
        if (phase==Core.IDLE || phase==Core.GRACE) {
            long deadline=since+(phase==Core.IDLE?timeout():60000);
            // Inexact allow-while-idle alarms are intentionally used; reminders may be late.
            alarms.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP,Math.max(now+1000,deadline),tick);
        }
    }
    private void channels() {
        NotificationManager nm=getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel(MONITOR_CHANNEL,"Monitoring",NotificationManager.IMPORTANCE_LOW));
        nm.createNotificationChannel(new NotificationChannel(ALERT_CHANNEL,"Idle confirmation",NotificationManager.IMPORTANCE_DEFAULT));
    }
    private PendingIntent open() { return PendingIntent.getActivity(this,0,new Intent(this,MainActivity.class),PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE); }
    private PendingIntent serviceAction(String action,int request) {
        return PendingIntent.getService(this,request,new Intent(this,MonitorService.class).setAction(action).putExtra("since",since),PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
    }
    private Notification foreground() {
        return new Notification.Builder(this,MONITOR_CHANNEL).setSmallIcon(android.R.drawable.stat_sys_data_bluetooth)
            .setContentTitle("DeerLink · Monitoring").setContentText(deviceName.isEmpty()?"Waiting for a Bluetooth audio device":"Monitoring " + deviceName)
            .setContentIntent(open()).setOngoing(true).setOnlyAlertOnce(true)
            .addAction(new Notification.Action.Builder(null,"Stop monitoring",serviceAction(STOP,1)).build()).build();
    }
    private void confirm() {
        Notification n=new Notification.Builder(this,ALERT_CHANNEL).setSmallIcon(android.R.drawable.stat_sys_data_bluetooth)
            .setContentTitle("You still there?").setContentText("No audio detected for " + (timeout()/60000) + " minutes.")
            .setStyle(new Notification.BigTextStyle().bigText("No audio detected for " + (timeout()/60000) + " minutes."))
            .setContentIntent(open()).setAutoCancel(false)
            .addAction(new Notification.Action.Builder(null,"Yes, I'm still here lmao",serviceAction(YES,2)).build())
            .addAction(new Notification.Action.Builder(null,"No, I'm busy",serviceAction(NO,3)).build()).build();
        getSystemService(NotificationManager.class).notify(ALERT_ID,n);
    }
    private void failure() {
        Intent settings=new Intent(Settings.ACTION_BLUETOOTH_SETTINGS);
        PendingIntent openSettings=PendingIntent.getActivity(this,5,settings,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
        Notification n=new Notification.Builder(this,ALERT_CHANNEL).setSmallIcon(android.R.drawable.stat_notify_error)
            .setContentTitle("Disconnect manually")
            .setContentText("Android doesn't allow DeerLink to disconnect this headset. Open Bluetooth settings.")
            .setStyle(new Notification.BigTextStyle().bigText("Android doesn't allow DeerLink to disconnect this headset. Open Bluetooth settings and disconnect " + deviceName + "."))
            .setContentIntent(openSettings).setAutoCancel(true).build();
        getSystemService(NotificationManager.class).notify(FAILURE_ID,n);
    }
    private void cancelAlert() { getSystemService(NotificationManager.class).cancel(ALERT_ID); }
    private void stopMonitoring() {
        getSharedPreferences(PREFS,MODE_PRIVATE).edit().putBoolean("enabled",false).putInt("phase",Core.OFF).putString("device","").apply();
        ((AlarmManager)getSystemService(ALARM_SERVICE)).cancel(PendingIntent.getService(this,4,new Intent(this,MonitorService.class).setAction(TICK),PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE));
        cancelAlert(); getSystemService(NotificationManager.class).cancel(FAILURE_ID);
        sendBroadcast(new Intent(UPDATE).setPackage(getPackageName()));
        stopForeground(STOP_FOREGROUND_REMOVE); stopSelf();
    }
    @Override public void onDestroy() {
        if (registered) { audio.unregisterAudioDeviceCallback(devices); audio.unregisterAudioPlaybackCallback(playback); registered=false; }
        super.onDestroy();
    }
    @Override public IBinder onBind(Intent intent) { return null; }
}
