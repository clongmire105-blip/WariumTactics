package com.grenadeMod;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

@Mod.EventBusSubscriber(modid = grenadeMod.MODID)
public class SmokingHandler {
    private static final Map<UUID, BlockPos> smokingLights = new HashMap<>();
    private static final Map<UUID, Long> smokingTracker = new HashMap<>();
    private static final Map<UUID, Integer> cigaretteCount = new HashMap<>();
    private static final long TWENTY_MINUTES_TICKS = 24000L;
    private static final long TEN_MINUTES_TICKS = 12000L;

    @SubscribeEvent
    public static void onEntityInteract(PlayerInteractEvent.EntityInteract event) {
        if (!(event.getTarget() instanceof Player targetPlayer)) return;
        Player sourcePlayer = event.getEntity();
        
        if (sourcePlayer.hasEffect(ModMobEffects.SMOKING.get())) {
            ItemStack offHand = targetPlayer.getOffhandItem();
            if (offHand.getItem() == ModItems.CIGARETTES.get()) {
                if (!sourcePlayer.level().isClientSide) {
                    targetPlayer.addEffect(new MobEffectInstance(ModMobEffects.SMOKING.get(), 1200, 0, false, false, true));
                    trackSmoking(targetPlayer);
                    
                    if (!targetPlayer.getAbilities().instabuild) {
                        offHand.hurtAndBreak(1, targetPlayer, (p) -> p.broadcastBreakEvent(InteractionHand.OFF_HAND));
                    }
                    
                    if (sourcePlayer instanceof ServerPlayer serverPlayer) {
                        net.minecraft.advancements.Advancement adv = serverPlayer.server.getAdvancements().getAdvancement(new net.minecraft.resources.ResourceLocation(grenadeMod.MODID, "butts_to_butts"));
                        if (adv != null) {
                            serverPlayer.getAdvancements().award(adv, "impossible");
                        }
                    }
                }
                event.setCancellationResult(net.minecraft.world.InteractionResult.SUCCESS);
                event.setCanceled(true);
            }
        }
    }

    @SubscribeEvent
    public static void onItemUse(PlayerInteractEvent.RightClickItem event) {
        Player player = event.getEntity();
        ItemStack mainHand = player.getMainHandItem();
        ItemStack offHand = player.getOffhandItem();

        if (mainHand.getItem() == ModItems.LIGHTER.get() && offHand.getItem() == ModItems.CIGARETTES.get()) {
            if (!player.level().isClientSide) {
                player.addEffect(new MobEffectInstance(ModMobEffects.SMOKING.get(), 1200, 0, false, false, true)); // 1 minute
                
                // Track for over-smoking death and nicotine addiction
                trackSmoking(player);

                if (!player.getAbilities().instabuild) {
                    offHand.hurtAndBreak(1, player, (p) -> p.broadcastBreakEvent(InteractionHand.OFF_HAND));
                    mainHand.hurtAndBreak(1, player, (p) -> p.broadcastBreakEvent(InteractionHand.MAIN_HAND));
                }
            }
            event.setCancellationResult(net.minecraft.world.InteractionResult.SUCCESS);
            event.setCanceled(true);
        } else if (mainHand.getItem() == ModItems.LIGHTER.get() && offHand.getItem() instanceof net.minecraft.world.item.BucketItem) {
            // Check if it's the oil bucket from crusty_chunks
            net.minecraft.resources.ResourceLocation oilBucketId = new net.minecraft.resources.ResourceLocation("crusty_chunks", "oil_bucket");
            if (net.minecraftforge.registries.ForgeRegistries.ITEMS.getKey(offHand.getItem()).equals(oilBucketId)) {
                if (!player.level().isClientSide) {
                    if (mainHand.isDamaged()) {
                        mainHand.setDamageValue(0);
                        if (!player.getAbilities().instabuild) {
                            player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(net.minecraft.world.item.Items.BUCKET));
                        }
                        player.level().playSound(null, player.getX(), player.getY(), player.getZ(), net.minecraft.sounds.SoundEvents.BUCKET_EMPTY, net.minecraft.sounds.SoundSource.PLAYERS, 1.0F, 1.0F);
                    }
                }
                event.setCancellationResult(net.minecraft.world.InteractionResult.SUCCESS);
                event.setCanceled(true);
            }
        }
    }

    private static void trackSmoking(Player player) {
        UUID uuid = player.getUUID();
        long currentTime = player.level().getGameTime();
        
        // Track for lung cancer (80 cigarettes in 20 mins)
        long firstTime = player.getPersistentData().getLong("FirstSmokingTime");
        int count = player.getPersistentData().getInt("CigaretteCount");

        if (firstTime == 0 || currentTime - firstTime > TWENTY_MINUTES_TICKS) {
            firstTime = currentTime;
            count = 1;
        } else {
            count++;
        }

        player.getPersistentData().putLong("FirstSmokingTime", firstTime);
        player.getPersistentData().putInt("CigaretteCount", count);

        if (count >= 80) {
            dieOfLungCancer(player);
        }

        // Track for Nicotine Addict (8 cigarettes in 10 mins)
        long addictFirstTime = player.getPersistentData().getLong("AddictSmokingTime");
        int addictCount = player.getPersistentData().getInt("AddictCigaretteCount");

        if (addictFirstTime == 0 || currentTime - addictFirstTime > TEN_MINUTES_TICKS) {
            addictFirstTime = currentTime;
            addictCount = 1;
        } else {
            addictCount++;
        }

        player.getPersistentData().putLong("AddictSmokingTime", addictFirstTime);
        player.getPersistentData().putInt("AddictCigaretteCount", addictCount);

        if (addictCount > 8) {
            player.addEffect(new MobEffectInstance(ModMobEffects.NICOTINE_ADDICT.get(), 72000)); // 1 hour
            // Reset addict count after applying effect to prevent immediate re-application? 
            // Or just let it refresh. Usually refreshing is fine.
            player.getPersistentData().remove("AddictSmokingTime");
            player.getPersistentData().remove("AddictCigaretteCount");
        }
    }

    private static void dieOfLungCancer(Player player) {
        if (player instanceof ServerPlayer serverPlayer) {
            // Grant advancement
            net.minecraft.advancements.Advancement adv = serverPlayer.server.getAdvancements().getAdvancement(new net.minecraft.resources.ResourceLocation(grenadeMod.MODID, "chainsmoker"));
            if (adv != null) {
                serverPlayer.getAdvancements().award(adv, "impossible");
            }
        }
        
        // Custom death message "[playername] died of lung cancer"
        // In 1.20.1, we can use a custom DamageSource
        net.minecraft.world.damagesource.DamageSource damageSource = new net.minecraft.world.damagesource.DamageSource(
            player.level().registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.DAMAGE_TYPE)
                .getHolderOrThrow(net.minecraft.world.damagesource.DamageTypes.GENERIC)
        ) {
            @Override
            public net.minecraft.network.chat.Component getLocalizedDeathMessage(net.minecraft.world.entity.LivingEntity entity) {
                return net.minecraft.network.chat.Component.literal(entity.getDisplayName().getString() + " died of lung cancer");
            }
        };

        player.hurt(damageSource, Float.MAX_VALUE);
        
        // Reset count
        player.getPersistentData().remove("FirstSmokingTime");
        player.getPersistentData().remove("CigaretteCount");
    }

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        
        Player player = event.player;
        Level level = player.level();
        
        if (player.hasEffect(ModMobEffects.SMOKING.get())) {
            // Light level 7
            if (!level.isClientSide) {
                updateSmokingLight(player);
            }
            
            // Particles every 15 seconds (300 ticks)
            // But requirement says "Every 15 seconds the player should emit 1-3 ... particles"
            // Usually this means it happens once every 15s.
            int duration = player.getEffect(ModMobEffects.SMOKING.get()).getDuration();
/*
            if (duration % 300 == 0) {
                emitParticles(player);
            }
*/
        } else {
            if (!level.isClientSide) {
                removeSmokingLight(player);
            }
        }
    }

    private static void emitParticles(Player player) {
        Level level = player.level();
        Vec3 headPos = player.getEyePosition();
        Vec3 look = player.getLookAngle();
        
        if (level instanceof ServerLevel serverLevel) {
            int count = serverLevel.random.nextInt(3) + 1;
            // To make particles shoot in a direction, we set the speed and count to 0 in some contexts, 
            // but in ServerLevel.sendParticles:
            // if count > 0, the last 4 parameters are "offset" and the 5th is "extraData" (usually speed).
            // Actually, for some particles, if count is 0, the speed is used for direction.
            // But for CAMPFIRE_COSY_SMOKE, it's easier to just give it a bit of velocity.
            serverLevel.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, 
                headPos.x, headPos.y, headPos.z, 
                0, // count 0 means we use dx, dy, dz as speed/direction
                look.x, look.y, look.z, 
                0.1); // speed
            
            if (count > 1) {
                for (int i = 1; i < count; i++) {
                    serverLevel.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, 
                        headPos.x, headPos.y, headPos.z, 
                        0, 
                        look.x + (serverLevel.random.nextDouble() - 0.5) * 0.1, 
                        look.y + (serverLevel.random.nextDouble() - 0.5) * 0.1, 
                        look.z + (serverLevel.random.nextDouble() - 0.5) * 0.1, 
                        0.1);
                }
            }
        }
    }

    private static void updateSmokingLight(Player player) {
        Level level = player.level();
        BlockPos pos = player.blockPosition().above(); // Light at head level approx
        if (level.getBlockState(pos).isAir()) {
            BlockPos oldPos = smokingLights.get(player.getUUID());
            if (oldPos != null && !oldPos.equals(pos)) {
                if (level.getBlockState(oldPos).is(ModBlocks.SMOKING_LIGHT.get())) {
                    level.removeBlock(oldPos, false);
                }
            }
            level.setBlock(pos, ModBlocks.SMOKING_LIGHT.get().defaultBlockState(), 3);
            smokingLights.put(player.getUUID(), pos);
        }
    }

    private static void removeSmokingLight(Player player) {
        BlockPos pos = smokingLights.remove(player.getUUID());
        if (pos != null) {
            Level level = player.level();
            if (level.getBlockState(pos).is(ModBlocks.SMOKING_LIGHT.get())) {
                level.removeBlock(pos, false);
            }
        }
    }

    @SubscribeEvent
    public static void onPlayerLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() != null) {
            cleanup(event.getEntity());
        }
    }

    @SubscribeEvent
    public static void onPlayerChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() != null) {
            cleanup(event.getEntity());
        }
    }

    @SubscribeEvent
    public static void onPlayerClone(PlayerEvent.Clone event) {
        if (event.getOriginal() != null) {
            cleanup(event.getOriginal());
        }
    }

    private static void cleanup(Player player) {
        removeSmokingLight(player);
        UUID uuid = player.getUUID();
        smokingTracker.remove(uuid);
        cigaretteCount.remove(uuid);
        smokingLights.remove(uuid);
    }

}
