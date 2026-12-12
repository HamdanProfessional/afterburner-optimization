package com.afterburner.loader.legacy.runtime;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.world.entity.schedule.Activity;

public class LegacySchedule {
    public static final int WORK_START_TIME = 2000;
    public static final int TOTAL_WORK_TIME = 9000;

    public static final LegacySchedule EMPTY = new LegacySchedule();
    public static final LegacySchedule SIMPLE = simple();
    public static final LegacySchedule VILLAGER_BABY = villagerBaby();
    public static final LegacySchedule VILLAGER_DEFAULT = villagerDefault();

    private final List<Keyframe> keyframes = new ArrayList<>();

    public LegacySchedule() {
    }

    protected final void addKeyframe(final int time, final Activity activity) {
        keyframes.add(new Keyframe(time, activity));
        keyframes.sort((first, second) -> Integer.compare(first.time, second.time));
    }

    public Activity getActivityAt(final int time) {
        Activity result = Activity.IDLE;
        for (final Keyframe keyframe : keyframes) {
            if (keyframe.time > time) {
                break;
            }
            result = keyframe.activity;
        }
        return result;
    }

    private static LegacySchedule simple() {
        final LegacySchedule schedule = new LegacySchedule();
        schedule.addKeyframe(0, Activity.IDLE);
        schedule.addKeyframe(WORK_START_TIME, Activity.WORK);
        schedule.addKeyframe(WORK_START_TIME + TOTAL_WORK_TIME, Activity.IDLE);
        return schedule;
    }

    private static LegacySchedule villagerBaby() {
        final LegacySchedule schedule = new LegacySchedule();
        schedule.addKeyframe(0, Activity.IDLE);
        schedule.addKeyframe(WORK_START_TIME, Activity.PLAY);
        schedule.addKeyframe(WORK_START_TIME + TOTAL_WORK_TIME, Activity.IDLE);
        return schedule;
    }

    private static LegacySchedule villagerDefault() {
        final LegacySchedule schedule = new LegacySchedule();
        schedule.addKeyframe(0, Activity.IDLE);
        schedule.addKeyframe(10, Activity.WORK);
        schedule.addKeyframe(9000, Activity.MEET);
        schedule.addKeyframe(11000, Activity.IDLE);
        schedule.addKeyframe(12000, Activity.REST);
        return schedule;
    }

    private record Keyframe(int time, Activity activity) {
    }
}
