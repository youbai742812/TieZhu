package io.github.youbai742812.tiezhu;

/** Runs without a phone, account or network. */
public final class PowerHintsTest {
    static void expect(boolean ok, String scenario) {
        if(!ok)throw new AssertionError(scenario);
        System.out.println("OK "+scenario);
    }
    public static void main(String[] args) {
        expect(PowerHints.route("iQOO","BBK").contains("后台高耗电"), "iQOO");
        expect(PowerHints.route("unknown","VIVO").contains("后台耗电管理"), "vivo manufacturer");
        expect(PowerHints.route("Redmi","unknown").contains("无限制"), "Redmi");
        expect(PowerHints.route("unknown","Xiaomi").contains("省电策略"), "Xiaomi manufacturer");
        expect(PowerHints.route("generic","Google").contains("电池"), "other Android");
        PowerHints h=new PowerHints();
        h.resume("qq-install",1000);
        expect(h.hint("qq-install",30999).isEmpty(),"ordinary install");
        expect(h.hint("qq-install",31000).contains("没收到"),"no reply");
        h.contact(32000);
        expect(h.hint("qq-install",32000).isEmpty(),"reply clears warning");
        h.contact(120000);
        expect(h.hint("qq-install",121000).contains("仍有回应"),"long install, active Termux");
        expect(h.hint("qq-install",150000).contains("没收到"),"quiet takes priority");
        expect(h.hint("nero",151000).isEmpty(),"new stage resets clocks");
        h.resume("libs-install",250000);
        expect(h.hint("libs-install",250001).isEmpty(),"return from settings");
        h.resume("login",0);
        expect(h.hint("login",300000).isEmpty(),"waiting for user is expected");
        h.resume("failed-qq-install",0);
        expect(h.hint("failed-qq-install",300000).isEmpty(),"keep actual installation error");
    }
}
