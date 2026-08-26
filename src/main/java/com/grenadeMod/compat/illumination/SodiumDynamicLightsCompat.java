package com.grenadeMod.compat.illumination;

import com.grenadeMod.ModEntities;
import com.grenadeMod.grenadeMod;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraftforge.fml.ModList;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;

/**
 * Optional Sodium Dynamic Lights / LambDynamicLights API bridge.
 *
 * This class deliberately avoids direct references to sodiumdynamiclights classes so Warium
 * Tactics still starts cleanly when the optional client mod is not installed.
 */
public final class SodiumDynamicLightsCompat {
    private static final String MOD_ID = "sodiumdynamiclights";
    private static boolean registered;

    private SodiumDynamicLightsCompat() {}

    public static void registerHandlers() {
        if (registered || !ModList.get().isLoaded(MOD_ID)) {
            return;
        }

        try {
            ClassLoader classLoader = Thread.currentThread().getContextClassLoader();
            Class<?> handlerInterface = Class.forName("dev.lambdaurora.lambdynlights.api.DynamicLightHandler", false, classLoader);
            Class<?> handlersClass = Class.forName("dev.lambdaurora.lambdynlights.api.DynamicLightHandlers", false, classLoader);
            Method registerMethod = handlersClass.getMethod("registerDynamicLightHandler", EntityType.class, handlerInterface);

            Object flareHandler = newHandler(handlerInterface, 12, 15);
            Object shellHandler = newHandler(handlerInterface, 15, 15);

            registerMethod.invoke(null, ModEntities.ILLUMINATION_FLARE_PROJECTILE.get(), flareHandler);
            registerMethod.invoke(null, ModEntities.ILLUMINATION_MORTAR_SHELL_PROJECTILE.get(), shellHandler);
            registerMethod.invoke(null, ModEntities.ILLUMINATION_ARTILLERY_SHELL_PROJECTILE.get(), shellHandler);

            registered = true;
            grenadeMod.LOGGER.info("Registered illumination shell dynamic light handlers for Sodium Dynamic Lights.");
        } catch (Throwable throwable) {
            grenadeMod.LOGGER.warn("Sodium Dynamic Lights is installed, but Warium Tactics could not register illumination shell light handlers.", throwable);
        }
    }

    private static Object newHandler(Class<?> handlerInterface, int flyingLuminance, int openedLuminance) {
        InvocationHandler invocationHandler = (proxy, method, args) -> {
            String name = method.getName();
            if ("getLuminance".equals(name)) {
                Object target = args != null && args.length > 0 ? args[0] : null;
                return luminanceFor(target, flyingLuminance, openedLuminance);
            }
            if ("isWaterSensitive".equals(name)) {
                return false;
            }
            if ("toString".equals(name)) {
                return "WariumTacticsIlluminationDynamicLightHandler";
            }
            if ("hashCode".equals(name)) {
                return System.identityHashCode(proxy);
            }
            if ("equals".equals(name)) {
                return proxy == (args != null && args.length > 0 ? args[0] : null);
            }
            return defaultValue(method.getReturnType());
        };
        return Proxy.newProxyInstance(handlerInterface.getClassLoader(), new Class<?>[]{handlerInterface}, invocationHandler);
    }

    private static int luminanceFor(Object target, int flyingLuminance, int openedLuminance) {
        if (!(target instanceof Entity entity) || entity.isRemoved()) {
            return 0;
        }
        if (target instanceof AbstractIlluminationProjectileEntity payload) {
            return payload.isOpened() ? openedLuminance : flyingLuminance;
        }
        return 0;
    }

    private static Object defaultValue(Class<?> returnType) {
        if (!returnType.isPrimitive()) {
            return null;
        }
        if (returnType == boolean.class) {
            return false;
        }
        if (returnType == byte.class) {
            return (byte) 0;
        }
        if (returnType == short.class) {
            return (short) 0;
        }
        if (returnType == int.class) {
            return 0;
        }
        if (returnType == long.class) {
            return 0L;
        }
        if (returnType == float.class) {
            return 0.0F;
        }
        if (returnType == double.class) {
            return 0.0D;
        }
        if (returnType == char.class) {
            return '\0';
        }
        return null;
    }
}
