package com.kystom;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.enchantment.Enchantment;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.ItemGroups;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.block.Blocks;
import net.minecraft.block.BlockState;
import net.minecraft.world.World;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

public class Kystom implements ModInitializer {
    public static final String MOD_ID = "kystom";
    public static final Item RAINBOW_SPEAR = register("rainbow_spear");
    public static final Item EMERALD_MACE = register("emerald_mace");
    public static final Item FIRE_MACE = register("fire_mace");
    private static final RegistryKey<Enchantment> BLEEDING = RegistryKey.of(RegistryKeys.ENCHANTMENT, Identifier.of(MOD_ID, "bleeding"));
    private static final Map<UUID, Bleed> BLEEDS = new HashMap<>();
    private static final Map<UUID, Long> COOLDOWNS = new HashMap<>();
    private static final Map<UUID, Long> BURNING = new HashMap<>();
    private static long serverTick = 0;

    private static Item register(String name) {
        return Registry.register(Registries.ITEM, Identifier.of(MOD_ID, name), new Item(new Item.Settings().maxCount(1)));
    }

    @Override public void onInitialize() {
        ItemGroupEvents.modifyEntriesEvent(ItemGroups.COMBAT).register(entries -> {
            entries.add(RAINBOW_SPEAR);
            entries.add(EMERALD_MACE);
            entries.add(FIRE_MACE);
        });
        PayloadTypeRegistry.playC2S().register(ToggleCloakPayload.ID, ToggleCloakPayload.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(ToggleCloakPayload.ID, (payload, context) -> context.server().execute(() -> {
            ServerPlayerEntity player = context.player();
            if (!player.getMainHandStack().isOf(RAINBOW_SPEAR) && !player.getOffHandStack().isOf(RAINBOW_SPEAR)) return;
            if (player.hasStatusEffect(net.minecraft.entity.effect.StatusEffects.INVISIBILITY)) {
                player.removeStatusEffect(net.minecraft.entity.effect.StatusEffects.INVISIBILITY);
            } else {
                player.addStatusEffect(new net.minecraft.entity.effect.StatusEffectInstance(net.minecraft.entity.effect.StatusEffects.INVISIBILITY, 20 * 60 * 60, 0, false, false, false));
                for (var entity : player.getWorld().getEntitiesByClass(MobEntity.class, player.getBoundingBox().expand(48), mob -> mob.getTarget() == player)) mob.setTarget(null);
            }
        }));

        AttackEntityCallback.EVENT.register((player, world, hand, target, hitResult) -> {
            if (world.isClient() || !(world instanceof ServerWorld serverWorld) || !(target instanceof LivingEntity victim) || !victim.isAlive()) return ActionResult.PASS;
            ItemStack weapon = player.getStackInHand(hand);
            if (weapon.isOf(EMERALD_MACE)) makeEmeraldTrap(serverWorld, victim);
            if (weapon.isOf(FIRE_MACE)) igniteTarget(serverWorld, victim);
            var entry = serverWorld.getRegistryManager().get(RegistryKeys.ENCHANTMENT).getEntry(BLEEDING);
            if (entry.isPresent() && EnchantmentHelper.getLevel(entry.get(), weapon) > 0) {
                UUID id = victim.getUuid();
                if (serverTick >= COOLDOWNS.getOrDefault(id, 0L) && !BLEEDS.containsKey(id)) {
                    BLEEDS.put(id, new Bleed(victim, serverTick + 600));
                    COOLDOWNS.put(id, serverTick + 1200);
                    spawnBlood(serverWorld, victim);
                }
            }
            return ActionResult.PASS;
        });
        ServerTickEvents.END_SERVER_TICK.register(this::tickEffects);
    }

    private static void makeEmeraldTrap(ServerWorld world, LivingEntity victim) {
        BlockPos center = victim.getBlockPos().add(-1, 0, -1);
        BlockPos[] offsets = {new BlockPos(0,0,0), new BlockPos(1,0,0), new BlockPos(0,0,1), new BlockPos(1,0,1)};
        for (BlockPos off : offsets) {
            BlockPos web = center.add(off);
            BlockPos emerald = web.down();
            if (world.getBlockState(web).isReplaceable() && world.isInBuildLimit(emerald)) {
                world.setBlockState(emerald, Blocks.EMERALD_BLOCK.getDefaultState());
                world.setBlockState(web, Blocks.COBWEB.getDefaultState());
            }
        }
        world.spawnParticles(ParticleTypes.HAPPY_VILLAGER, victim.getX(), victim.getY() + 0.5, victim.getZ(), 18, 0.5, 0.5, 0.5, 0.05);
    }

    private static void igniteTarget(ServerWorld world, LivingEntity victim) {
        UUID id = victim.getUuid();
        BURNING.put(id, serverTick + 600); // 30 seconds; the fire is continually refreshed so water cannot put it out.
        victim.setOnFireFor(2);
        BlockPos c = victim.getBlockPos();
        for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) {
            BlockPos p = c.add(x, 0, z);
            if (world.getBlockState(p).isAir() && world.getBlockState(p.down()).isSolidBlock(world, p.down())) world.setBlockState(p, Blocks.FIRE.getDefaultState());
        }
        world.spawnParticles(ParticleTypes.FLAME, victim.getX(), victim.getY() + 0.7, victim.getZ(), 30, 0.8, 0.5, 0.8, 0.04);
    }

    private void tickEffects(MinecraftServer server) {
        serverTick++;
        Iterator<Map.Entry<UUID, Bleed>> it = BLEEDS.entrySet().iterator();
        while (it.hasNext()) {
            Bleed b = it.next().getValue();
            if (!b.victim.isAlive() || serverTick >= b.endsAt) { it.remove(); continue; }
            if ((serverTick - b.startedAt) % 100 == 0 && b.victim.getWorld() instanceof ServerWorld w) {
                b.victim.damage(w, w.getDamageSources().magic(), 4.0f); spawnBlood(w, b.victim);
            }
        }
        BURNING.entrySet().removeIf(e -> {
            LivingEntity living = null;
            for (ServerWorld world : server.getWorlds()) {
                var found = world.getEntity(e.getKey());
                if (found instanceof LivingEntity candidate) { living = candidate; break; }
            }
            if (serverTick >= e.getValue() || living == null || !living.isAlive()) return true;
            living.setOnFireFor(2);
            return false;
        });
        COOLDOWNS.entrySet().removeIf(e -> e.getValue() <= serverTick && !BLEEDS.containsKey(e.getKey()));
    }
    private static void spawnBlood(ServerWorld world, LivingEntity victim) {
        Vec3d p = victim.getPos().add(0, victim.getHeight() * 0.55, 0);
        world.spawnParticles(ParticleTypes.DAMAGE_INDICATOR, p.x, p.y, p.z, 9, 0.28, 0.35, 0.28, 0.08);
        world.spawnParticles(ParticleTypes.CRIT, p.x, p.y, p.z, 5, 0.22, 0.25, 0.22, 0.04);
    }
    private static final class Bleed {
        final LivingEntity victim; final long startedAt; final long endsAt;
        Bleed(LivingEntity victim, long endsAt) { this.victim = victim; this.startedAt = serverTick; this.endsAt = endsAt; }
    }
}
