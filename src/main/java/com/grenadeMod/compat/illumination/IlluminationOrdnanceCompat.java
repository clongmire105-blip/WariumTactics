package com.grenadeMod.compat.illumination;

import com.grenadeMod.ModItems;
import com.grenadeMod.grenadeMod;
import net.mcreator.crustychunks.procedures.ProjectilelibsProcedure;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.mcreator.crustychunks.entity.FlareProjectileEntity;
import net.mcreator.crustychunks.entity.CannonMuzzleFlashProducerEntity;
import net.mcreator.crustychunks.init.CrustyChunksModEntities;
import net.mcreator.crustychunks.init.CrustyChunksModParticleTypes;
import net.mcreator.crustychunks.init.CrustyChunksModSounds;
import net.mcreator.crustychunks.procedures.ArtilleryCannonFireSoundProcedure;
import net.mcreator.crustychunks.procedures.MortarFireSoundProcedure;
import net.minecraftforge.registries.ForgeRegistries;

@Mod.EventBusSubscriber(modid = grenadeMod.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class IlluminationOrdnanceCompat {
    public static final String TAG_FLARE_PAYLOAD = "WT_IlluminationFlare";
    public static final String TAG_ARTILLERY_PAYLOAD = "WT_IlluminationArtillery";
    public static final String NATIVE_FLARE_MARKER = "WT_ILLUMINATION_FLARE";

    private static final ResourceLocation FLARE_PISTOL = new ResourceLocation("crusty_chunks", "flare_pistol");
    private static final ResourceLocation MORTAR = new ResourceLocation("crusty_chunks", "mortar");
    private static final ResourceLocation ARTILLERY_BREECH = new ResourceLocation("crusty_chunks", "artillerybreech");
    private static final ResourceLocation ARTILLERY_BARREL = new ResourceLocation("crusty_chunks", "artillery_barrel");

    private IlluminationOrdnanceCompat() {}

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        if (event.getHand() != InteractionHand.MAIN_HAND || event.getLevel().isClientSide()) {
            return;
        }

        BlockState state = event.getLevel().getBlockState(event.getPos());
        ItemStack held = event.getItemStack();

        if (held.is(ModItems.ILLUMINATION_MORTAR_SHELL.get()) && isBlock(state, MORTAR)) {
            if (fireMortar(event.getLevel(), event.getPos(), state, event.getEntity(), held)) {
                event.setCanceled(true);
                event.setCancellationResult(InteractionResult.SUCCESS);
            }
            return;
        }

        if (held.is(ModItems.ILLUMINATION_ARTILLERY_SHELL.get()) && isBlock(state, ARTILLERY_BREECH)) {
            if (loadArtilleryStarShell(event.getLevel(), event.getPos(), state, event.getEntity(), held)) {
                event.setCanceled(true);
                event.setCancellationResult(InteractionResult.SUCCESS);
            }
        }
    }

    public static boolean handleFlareReload(Level level, Entity entity, ItemStack mainhand, ItemStack offhand) {
        if (!(entity instanceof Player player) || !isItem(mainhand, FLARE_PISTOL)) {
            return false;
        }

        CompoundTag tag = mainhand.getOrCreateTag();
        boolean loaded = tag.getBoolean("Loaded");
        boolean illumination = tag.getBoolean(TAG_FLARE_PAYLOAD);

        if (offhand.isEmpty() && loaded && illumination) {
            tag.putBoolean("Loaded", false);
            tag.putBoolean(TAG_FLARE_PAYLOAD, false);
            player.drop(new ItemStack(ModItems.ILLUMINATION_FLARE_CHARGE.get()), true);
            player.getCooldowns().addCooldown(mainhand.getItem(), 20);
            playSound(level, player.blockPosition(), CrustyChunksModSounds.REVOLVER.get(), 1.0F, 0.85F);
            return true;
        }

        if (offhand.is(ModItems.ILLUMINATION_FLARE_CHARGE.get()) && !loaded) {
            tag.putBoolean("Loaded", true);
            tag.putBoolean(TAG_FLARE_PAYLOAD, true);
            tag.putString("geckoAnim", "load");
            if (!player.getAbilities().instabuild) {
                offhand.shrink(1);
            }
            player.getCooldowns().addCooldown(mainhand.getItem(), 20);
            playSound(level, player.blockPosition(), CrustyChunksModSounds.REVOLVER.get(), 1.0F, 1.0F);
            return true;
        }

        return false;
    }

    public static boolean handleFlareFire(Level level, double x, double y, double z, Entity entity, ItemStack pistol) {
        if (!(entity instanceof LivingEntity shooter) || !isItem(pistol, FLARE_PISTOL)) {
            return false;
        }
        CompoundTag tag = pistol.getOrCreateTag();
        if (!tag.getBoolean("Loaded") || !tag.getBoolean(TAG_FLARE_PAYLOAD)) {
            return false;
        }

        tag.putString("geckoAnim", "fire");
        tag.putBoolean("Loaded", false);
        tag.putBoolean(TAG_FLARE_PAYLOAD, false);

        if (!level.isClientSide) {
            Vec3 look = shooter.getLookAngle();
            spawnIlluminationFlare(
                    (ServerLevel) level,
                    shooter,
                    new Vec3(shooter.getX(), shooter.getEyeY() - 0.1D, shooter.getZ()),
                    look.normalize().scale(3.0D),
                    25,
                    10,
                    false
            );
            playSound(level, BlockPos.containing(x, y, z), CrustyChunksModSounds.FLAREGUN.get(), 2.0F, 1.0F);
        }
        if (entity instanceof Player player) {
            player.getCooldowns().addCooldown(pistol.getItem(), 20);
        }
        return true;
    }

    private static boolean fireMortar(Level level, BlockPos pos, BlockState state, Player player, ItemStack held) {
        BlockEntity be = level.getBlockEntity(pos);
        if (be == null) {
            return false;
        }
        CompoundTag data = be.getPersistentData();
        if (data.getDouble("cooldown") > 0.0D) {
            return false;
        }

        Direction facing = horizontalFacing(state);
        double pitch = data.getDouble("Pitch") + 0.5D;
        double xDir = data.getDouble("X") + facing.getStepX();
        double zDir = data.getDouble("Z") + facing.getStepZ();
        if (xDir * zDir == 0.0D) {
            xDir = facing.getStepX();
            zDir = facing.getStepZ();
        }

        IlluminationMortarShellEntity projectile = new IlluminationMortarShellEntity(level, player);
        projectile.setPos(pos.getX() + 0.5D, pos.getY() + 3.0D, pos.getZ() + 0.5D);
        projectile.shoot(xDir / 2.0D, pitch, zDir / 2.0D, 5.0F, 5.0F);
        level.addFreshEntity(projectile);

        if (!player.getAbilities().instabuild) {
            held.shrink(1);
        }
        data.putDouble("cooldown", 4.0D);
        be.setChanged();
        level.sendBlockUpdated(pos, state, state, 3);
        // Use Warium's exact mortar sound stack instead of an approximation.
        MortarFireSoundProcedure.execute(level, pos.getX() + 0.5D, pos.getY() + 1.2D, pos.getZ() + 0.5D);
        if (level instanceof ServerLevel serverLevel) {
            serverLevel.sendParticles(CrustyChunksModParticleTypes.GUN_SMOKE.get(),
                    pos.getX() + 0.5D, pos.getY() + 1.2D, pos.getZ() + 0.5D,
                    10, 0.2D, 0.2D, 0.2D, 0.02D);
        }
        return true;
    }

    private static boolean loadArtilleryStarShell(Level level, BlockPos pos, BlockState state, Player player, ItemStack held) {
        BlockEntity be = level.getBlockEntity(pos);
        if (be == null) {
            return false;
        }
        CompoundTag data = be.getPersistentData();
        if (data.getBoolean("Loaded")) {
            return false;
        }

        data.putBoolean("Loaded", true);
        data.putBoolean(TAG_ARTILLERY_PAYLOAD, true);
        data.putBoolean("HE", false);
        data.putBoolean("AP", false);
        data.putBoolean("GAS", false);
        data.putBoolean("FIRE", false);
        if (!player.getAbilities().instabuild) {
            held.shrink(1);
        }
        be.setChanged();
        level.sendBlockUpdated(pos, state, state, 3);
        playSound(level, pos, SoundEvents.IRON_DOOR_OPEN, 1.0F, 0.4F);
        return true;
    }

    public static boolean handleArtilleryFire(Level level, double x, double y, double z, BlockState state) {
        if (level.isClientSide) {
            return false;
        }
        BlockPos pos = BlockPos.containing(x, y, z);
        BlockEntity be = level.getBlockEntity(pos);
        if (be == null) {
            return false;
        }
        CompoundTag data = be.getPersistentData();
        if (!data.getBoolean("Loaded") || !data.getBoolean("Charge") || !data.getBoolean(TAG_ARTILLERY_PAYLOAD)) {
            return false;
        }
        if (data.getDouble("cooldown") > 0.0D) {
            return false;
        }

        Direction facing = horizontalFacing(state);
        int barrels = countArtilleryBarrels(level, pos, facing);
        data.putDouble("Barrels", barrels);

        double pitch = data.getDouble("Pitch") + 0.5D;
        double xDir = data.getDouble("X") + facing.getStepX();
        double zDir = data.getDouble("Z") + facing.getStepZ();
        if (xDir * zDir == 0.0D) {
            xDir = facing.getStepX();
            zDir = facing.getStepZ();
        }

        double speed = (3.0D + barrels / 1.25D) * safeRplSpeedMultiplier();
        float inaccuracy = (float) (14.0D / (Math.max(1, barrels) * 1.5D));

        IlluminationArtilleryShellEntity projectile = new IlluminationArtilleryShellEntity(level, x + 0.5D, y + 0.5D, z + 0.5D);
        projectile.setPos(
                x + facing.getStepX() * (2.0D + barrels) + 0.5D,
                y + 0.5D,
                z + facing.getStepZ() * (2.0D + barrels) + 0.5D);
        projectile.shoot(xDir, pitch, zDir, (float) speed, inaccuracy);
        level.addFreshEntity(projectile);

        data.putBoolean("Loaded", false);
        data.putBoolean("Charge", false);
        data.putBoolean(TAG_ARTILLERY_PAYLOAD, false);
        data.putDouble("cooldown", 50.0D);
        be.setChanged();
        level.sendBlockUpdated(pos, state, state, 3);
        ArtilleryCannonFireSoundProcedure.execute(level, x, y, z);
        spawnNativeArtilleryMuzzleFlash((ServerLevel) level, projectile.position(), new Vec3(xDir, pitch, zDir));
        return true;
    }

    /**
     * Creates the sole flare entity used by an illumination payload. The entity is
     * Warium's flare, so its normal particle trail, red glare, and timeout remain
     * intact while the tactics light manager supplies the broad ground coverage.
     */
    public static FlareProjectileEntity spawnIlluminationFlare(ServerLevel level, Entity owner, Vec3 position,
                                                                 Vec3 velocity, int radius, int sampleStep,
                                                                 boolean deployed) {
        FlareProjectileEntity flare = new FlareProjectileEntity(CrustyChunksModEntities.FLARE_PROJECTILE.get(), level);
        flare.setOwner(owner);
        flare.setCustomName(Component.literal(NATIVE_FLARE_MARKER));
        flare.setCustomNameVisible(false);
        flare.setPos(position.x, position.y, position.z);
        flare.setDeltaMovement(velocity);
        flare.setNoGravity(deployed);
        flare.noPhysics = deployed;
        flare.setCritArrow(true);
        if (velocity.lengthSqr() > 1.0E-6D) {
            float yaw = (float) Math.toDegrees(Math.atan2(-velocity.x, velocity.z));
            float pitch = (float) Math.toDegrees(Math.atan2(-velocity.y, Math.sqrt(velocity.x * velocity.x + velocity.z * velocity.z)));
            flare.setYRot(yaw);
            flare.setXRot(pitch);
            flare.yRotO = yaw;
            flare.xRotO = pitch;
        }
        IlluminationServerLightManager.attachNativeFlare(flare, radius, sampleStep, deployed ? 0 : 50);
        level.addFreshEntity(flare);
        return flare;
    }

    private static void spawnNativeArtilleryMuzzleFlash(ServerLevel level, Vec3 position, Vec3 direction) {
        CannonMuzzleFlashProducerEntity flash = new CannonMuzzleFlashProducerEntity(
                CrustyChunksModEntities.CANNON_MUZZLE_FLASH_PRODUCER.get(), level);
        flash.setPos(position.x, position.y, position.z);
        Vec3 normalized = direction.lengthSqr() > 1.0E-6D ? direction.normalize() : new Vec3(0.0D, 0.0D, 1.0D);
        flash.shoot(normalized.x, normalized.y, normalized.z, 1.0F, 1.0F);
        flash.setCritArrow(true);
        flash.setBaseDamage(0.0D);
        level.addFreshEntity(flash);
    }

    private static int countArtilleryBarrels(Level level, BlockPos breechPos, Direction facing) {
        int barrels = 0;
        for (int i = 1; i <= 10; i++) {
            BlockPos check = breechPos.relative(facing, i);
            if (isBlock(level.getBlockState(check), ARTILLERY_BARREL)) {
                barrels++;
            } else {
                break;
            }
        }
        return barrels;
    }

    private static double safeRplSpeedMultiplier() {
        try {
            return ProjectilelibsProcedure.execute();
        } catch (Throwable ignored) {
            return 1.0D;
        }
    }

    private static Direction horizontalFacing(BlockState state) {
        if (state.hasProperty(BlockStateProperties.HORIZONTAL_FACING)) {
            return state.getValue(BlockStateProperties.HORIZONTAL_FACING);
        }
        if (state.hasProperty(BlockStateProperties.FACING)) {
            Direction direction = state.getValue(BlockStateProperties.FACING);
            if (direction.getAxis().isHorizontal()) {
                return direction;
            }
        }
        return Direction.NORTH;
    }

    private static boolean isItem(ItemStack stack, ResourceLocation id) {
        Item item = stack.getItem();
        return id.equals(ForgeRegistries.ITEMS.getKey(item));
    }

    private static boolean isBlock(BlockState state, ResourceLocation id) {
        Block block = state.getBlock();
        return id.equals(ForgeRegistries.BLOCKS.getKey(block));
    }

    private static void playSound(Level level, BlockPos pos, net.minecraft.sounds.SoundEvent event, float volume, float pitch) {
        level.playSound(null, pos, event, SoundSource.NEUTRAL, volume, pitch);
    }
}
