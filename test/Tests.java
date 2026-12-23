package io.github.aryan_techie.pbbattery;

import io.github.aryan_techie.pbbattery.Rules.Say;

/** Plain Java tests, run by "./build.sh test". No test library needed. */
public final class Tests {
    private static final boolean ON = true, OFF = false;
    private static int checks;

    /** A phone with a clock: sends readings to the rules like the app does, and writes down what is said. */
    private static final class Phone {
        final Rules rules = new Rules();
        final StringBuilder said = new StringBuilder();
        long now = 1_000_000;

        Phone at(int level, boolean on) {
            Say s = rules.reading(level, on, now);
            if (s != Say.NOTHING) said.append(level).append(s).append(' ');
            return this;
        }

        /** Holds the reading for some seconds and rechecks exactly when the rules ask for it. */
        Phone hold(int level, boolean on, int seconds) {
            long end = now + seconds * 1000L;
            at(level, on);
            for (long w = rules.recheck(now); w >= 0 && now + w <= end; w = rules.recheck(now)) {
                now += w;
                at(level, on);
            }
            now = end;
            return this;
        }

        /** Moves the level one percent every two minutes. */
        Phone run(int from, int to, boolean on) {
            for (int l = from; l != to; l += to > from ? 1 : -1) hold(l, on, 120);
            return hold(to, on, 120);
        }

        String said() {
            String s = said.toString().trim();
            said.setLength(0);
            return s;
        }
    }

    public static void main(String[] args) {
        defaults();
        customLimits();
        grace();
        cable();
        flapping();
        restarts();
        changingLimits();
        pace();
        System.out.println(checks + " checks passed");
    }

    private static void defaults() {
        eq("drain", new Phone().run(60, 0, OFF).said(), "20CONNECT 15CONNECT 10CONNECT 5CONNECT");
        eq("charge", new Phone().run(30, 100, ON).said(), "80DISCONNECT 90DISCONNECT 100DISCONNECT");
        eq("drain inside the limits", new Phone().run(79, 21, OFF).said(), "");
        eq("charge inside the limits", new Phone().run(1, 79, ON).said(), "");
        eq("full but not on the charger", new Phone().hold(100, OFF, 600).said(), "");
        eq("low but on the charger", new Phone().hold(3, ON, 600).said(), "");
        eq("start far below the limit", new Phone().hold(7, OFF, 600).said(), "7CONNECT");
        eq("sudden drop skips steps", new Phone().hold(20, OFF, 120).hold(9, OFF, 120).said(), "20CONNECT 9CONNECT");
        eq("said once, not every minute", new Phone().hold(20, OFF, 7200).said(), "20CONNECT");
    }

    private static void customLimits() {
        eq("30/90", limits(30, 90).run(60, 0, OFF).said(), "30CONNECT 15CONNECT 10CONNECT 5CONNECT");
        eq("30/90 up", limits(30, 90).run(20, 100, ON).said(), "90DISCONNECT 100DISCONNECT");
        eq("10/100", limits(10, 100).run(60, 0, OFF).said(), "10CONNECT 5CONNECT");
        eq("10/100 up", limits(10, 100).run(50, 100, ON).said(), "100DISCONNECT");
        eq("lowest limit", limits(5, 80).run(30, 0, OFF).said(), "5CONNECT");
        eq("limits next to each other", limits(50, 55).run(60, 45, OFF).said(), "50CONNECT");
        eq("limits next to each other, up", limits(50, 55).run(45, 60, ON).said(), "55DISCONNECT");
        for (int low = Rules.LOW_MIN; low <= Rules.LOW_MAX; low += Rules.STEP)
            for (int high = Rules.HIGH_MIN; high <= Rules.HIGH_MAX; high += Rules.STEP) {
                eq("first low reminder " + low, limits(low, high).run(low + 4, low, OFF).said(), low + "CONNECT");
                eq("first high reminder " + high, limits(low, high).run(high - 4, high, ON).said(), high + "DISCONNECT");
            }
        Rules r = new Rules();
        r.limits(-10, 400);
        eq("out of range", r.low() + "/" + r.high(), Rules.LOW_MIN + "/" + Rules.HIGH_MAX);
        r.limits(90, 10);
        eq("swapped", r.low() + "/" + r.high(), Rules.LOW_MAX + "/" + Rules.HIGH_MIN);
        eq("needs, low", new Rules().needs(20, OFF), Say.CONNECT);
        eq("needs, high", new Rules().needs(80, ON), Say.DISCONNECT);
        eq("needs, fine", new Rules().needs(50, ON), Say.NOTHING);
    }

    private static void grace() {
        Phone p = new Phone();
        eq("quiet for the first 59 s", p.hold(20, OFF, 59).said(), "");
        eq("recheck time", p.rules.recheck(p.now), 1000L);
        eq("asks after 60 s", p.hold(20, OFF, 1).said(), "20CONNECT");
        eq("nothing left to wait for", p.rules.recheck(p.now), -1L);
        eq("charger switched by itself", new Phone().hold(80, ON, 40).hold(80, OFF, 600).said(), "");
        eq("a level change does not restart the wait", new Phone().hold(20, OFF, 40).hold(19, OFF, 25).said(), "19CONNECT");
        eq("from one side to the other", new Phone().hold(20, OFF, 50).hold(85, ON, 59).said(), "");
        eq("back inside the limit", new Phone().hold(20, OFF, 30).hold(21, OFF, 300).said(), "");
    }

    private static void cable() {
        eq("connected after a reminder", new Phone().hold(20, OFF, 60).hold(20, ON, 300).said(), "20CONNECT 20CHARGING");
        eq("disconnected after a reminder", new Phone().hold(80, ON, 60).hold(80, OFF, 300).said(), "80DISCONNECT 80STOPPED");
        eq("no reminder, no answer", new Phone().hold(50, OFF, 60).hold(50, ON, 60).hold(50, OFF, 60).said(), "");
        eq("a full day", new Phone().run(60, 20, OFF).run(20, 80, ON).run(80, 20, OFF).said(),
                "20CONNECT 20CHARGING 80DISCONNECT 80STOPPED 20CONNECT");
        eq("put back on the charger too early", new Phone().hold(85, ON, 60).hold(85, OFF, 60).hold(85, ON, 60).said(),
                "85DISCONNECT 85STOPPED 85DISCONNECT");
    }

    private static void flapping() {
        Phone p = new Phone();
        for (int i = 0; i < 100; i++) p.hold(20, i % 2 == 0 ? OFF : ON, 5);
        eq("loose cable before a reminder: silence", p.said(), "");
        p = new Phone().hold(20, OFF, 60);
        for (int i = 0; i < 100; i++) p.hold(20, i % 2 == 0 ? ON : OFF, 2);
        eq("loose cable after a reminder: one answer", p.said(), "20CONNECT 20CHARGING");
        eq("left unplugged in the end: asks again", p.hold(20, OFF, 60).said(), "20CONNECT");
        p = new Phone();
        for (int i = 0; i < 50; i++) p.hold(20 + i % 2, OFF, 120);
        eq("level flickers around the low limit", p.said(), "20CONNECT");
        p = new Phone();
        for (int i = 0; i < 50; i++) p.hold(80 - i % 2, ON, 120);
        eq("level flickers around the high limit", p.said(), "80DISCONNECT");
    }

    private static void restarts() {
        eq("same reminder is not repeated", restart(new Phone().hold(20, OFF, 60)).hold(20, OFF, 600).said(), "");
        eq("next step still comes", restart(new Phone().hold(20, OFF, 60)).run(20, 15, OFF).said(), "15CONNECT");
        eq("cable moved while away: no late answer", restart(new Phone().hold(20, OFF, 60)).hold(30, ON, 600).said(), "");
        eq("cable moves after the restart", restart(new Phone().hold(20, OFF, 60)).hold(19, OFF, 5).hold(19, ON, 5).said(), "19CHARGING");
        eq("restart while waiting", restart(new Phone().hold(20, OFF, 30)).hold(20, OFF, 60).said(), "20CONNECT");
        eq("charged while the phone was off", restart(new Phone().run(20, 14, OFF)).run(60, 20, OFF).said(), "20CONNECT");
        eq("first start ever", new Phone().hold(50, ON, 60).said(), "");
    }

    private static void changingLimits() {
        Phone p = new Phone().hold(35, OFF, 600);
        p.rules.limits(40, 80);
        eq("raised above the level: asks", p.hold(35, OFF, 60).said(), "35CONNECT");
        p.rules.limits(45, 80);
        eq("raised again: already said", p.hold(35, OFF, 600).said(), "");
        p.rules.limits(20, 80);
        eq("lowered: quiet until the new limit", p.run(35, 21, OFF).said(), "");
        eq("lowered: asks at the new limit", p.hold(20, OFF, 60).said(), "20CONNECT");
        p = new Phone().hold(80, ON, 60);
        p.rules.limits(20, 95);
        eq("high limit raised", p.run(80, 95, ON).said(), "80DISCONNECT 95DISCONNECT");
        p = new Phone().hold(20, OFF, 30);
        p.rules.limits(10, 80);
        eq("changed while waiting", p.hold(20, OFF, 600).said(), "");
    }

    private static void pace() {
        Pace p = new Pace();
        long hour = 3_600_000;
        eq("not started", p.perHour(50, hour), 0.0);
        p.start(80, 0);
        eq("too early", p.perHour(70, hour / 10), 0.0);
        eq("too little change", p.perHour(79, hour), 0.0);
        eq("drain", p.perHour(70, hour), 10.0);
        eq("empty in", p.minutesLeft(70, false, hour), 420);
        eq("full in", up(20, 60, hour), 60);
        eq("draining on the charger", p.minutesLeft(70, true, hour), -1);
        eq("clock went back", p.perHour(70, -hour), 0.0);
        eq("microamps", Pace.milliamps(-412_000), 412);
        eq("milliamps", Pace.milliamps(1850), 1850);
        eq("not measured", Pace.milliamps(Long.MIN_VALUE), -1);
        eq("not measured, 32 bit", Pace.milliamps(Integer.MIN_VALUE), -1);
        eq("zero", Pace.milliamps(0), -1);
    }

    private static int up(int from, int to, long time) {
        Pace p = new Pace();
        p.start(from, 0);
        return p.minutesLeft(to, true, time);
    }

    private static Phone limits(int low, int high) {
        Phone p = new Phone();
        p.rules.limits(low, high);
        return p;
    }

    /** A new process with only what the app saves. */
    private static Phone restart(Phone old) {
        Phone p = new Phone();
        p.now = old.now;
        p.rules.limits(old.rules.low(), old.rules.high());
        p.rules.restore(old.rules.told(), old.rules.plugged());
        return p;
    }

    private static void eq(String what, Object got, Object want) {
        checks++;
        if (!got.equals(want)) throw new AssertionError(what + ": got \"" + got + "\", want \"" + want + "\"");
    }
}
