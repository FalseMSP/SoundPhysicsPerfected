package com.redsmods.sound_physics_perfected;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
public final class DopplerHelper {
    public static final double TICKSECONDS = 1.0 / 20.0;
    public static final double MAXSPEED = 200.0; // in m/s
    public static final double SMOOTHING = 1.0 - Math.exp(-TICKSECONDS / (100.0 / 1000.0));

    private static Level lastLevel;
    private static long lastTick = Long.MIN_VALUE;
    private static Vec3 lastEye = Vec3.ZERO;
    private static Vec3 listenerVelocity = Vec3.ZERO;

    private DopplerHelper() {
    }

    public static Vec3 listenerVelocity() {
        Minecraft client = Minecraft.getInstance();
        if (client == null || client.player == null || client.level == null) {
            reset();
            return Vec3.ZERO;
        }

        Level level = client.level;
        Player player = client.player;
        long now = level.getGameTime();
        Vec3 eye = player.getEyePosition();

        if (level != lastLevel || now < lastTick) {
            lastLevel = level;
            lastTick = now;
            lastEye = eye;
            listenerVelocity = Vec3.ZERO;
            return Vec3.ZERO;
        }

        if (now == lastTick) {
            return listenerVelocity;
        }

        if (now - lastTick > 20) {
            lastTick = now;
            lastEye = eye;
            listenerVelocity = Vec3.ZERO;
            return Vec3.ZERO;
        }

        double ticks = now - lastTick;
        Vec3 instantVelocity = eye.subtract(lastEye).scale(20.0 / ticks);
        lastTick = now;
        lastEye = eye;
        // SHIIIIIIIIT
        if (instantVelocity.length() > MAXSPEED) {
            instantVelocity = Vec3.ZERO;
        }

        listenerVelocity = listenerVelocity.scale(1.0 - SMOOTHING).add(instantVelocity.scale(SMOOTHING));
        return listenerVelocity;
    }

    private static void reset() {
        lastLevel = null;
        lastTick = Long.MIN_VALUE;
        lastEye = Vec3.ZERO;
        listenerVelocity = Vec3.ZERO;
    }
}
