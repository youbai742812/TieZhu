package io.github.youbai742812.tiezhu;

import java.util.Locale;

/** Elapsed times only. There is no timeout that cancels a user's install. */
final class PowerHints {
    private static final long QUIET_MS = 30000L, SLOW_MS = 120000L;
    private long started, lastContact;
    private String phase="";

    static String route(String brand, String maker) {
        String device=(brand+" "+maker).toLowerCase(Locale.ROOT);
        if(device.contains("vivo") || device.contains("iqoo"))
            return "在手机设置里搜「后台耗电管理」或「后台高耗电」。找到 Termux，选择「允许后台高耗电」。";
        if(device.contains("xiaomi") || device.contains("redmi") || device.contains("poco"))
            return "打开 Termux 的应用信息，点「省电策略」或「应用智能省电」，选择「无限制」。";
        return "打开 Termux 的应用信息，找「电池」或「耗电管理」，选择「允许后台运行」或「不受限制」。各机型名称可能不同。";
    }

    void resume(String stage, long now) {
        phase=stage;
        started=lastContact=now;
    }

    void contact(long now) { lastContact=now; }

    String hint(String stage, long now) {
        if(!phase.equals(stage))resume(stage,now);
        if(stage.equals("online") || stage.equals("login") || stage.equals("window") ||
           stage.equals("start") || stage.equals("stopped") || stage.startsWith("failed-"))return "";
        if(now-lastContact>=QUIET_MS)
            return "30 秒没收到 Termux 的回应。打开一次 Termux 再切回来。若经常在锁屏后中断，点「后台省电」查看设置。";
        if(now-started>=SLOW_MS && (stage.endsWith("-install") || stage.equals("libs") || stage.equals("qq")))
            return "这一步已超过 2 分钟，Termux 仍有回应。首次解包可能较慢，请先别重复启动。";
        return "";
    }
}
