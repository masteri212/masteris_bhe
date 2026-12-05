package com.masteri.bhe.gametest;

import com.masteri.bhe.MasteriBHE;
import com.masteri.bhe.block.entity.MassInputPortBlockEntity;
import com.masteri.bhe.block.entity.ReactorCoreBlockEntity;
import com.masteri.bhe.block.entity.ReactorCoreBlockEntity.Fault;
import com.masteri.bhe.block.entity.ReactorCoreBlockEntity.FixResult;
import com.masteri.bhe.block.entity.ReactorRedstonePortBlockEntity;
import com.masteri.bhe.config.ReactorConfig;
import com.masteri.bhe.multiblock.ReactorStructure;
import com.masteri.bhe.reactor.ReactorState;
import com.masteri.bhe.reactor.RedstoneChannel;
import com.masteri.bhe.reactor.VentingLance;
import com.masteri.bhe.registry.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayDeque;

import static com.masteri.bhe.gametest.FailureGameTests.expect;
import static com.masteri.bhe.gametest.ReactorGameTests.ARENA;
import static com.masteri.bhe.gametest.ReactorGameTests.build;
import static com.masteri.bhe.gametest.ReactorGameTests.call;
import static com.masteri.bhe.gametest.ReactorGameTests.get;
import static com.masteri.bhe.gametest.ReactorGameTests.ignite;
import static com.masteri.bhe.gametest.ReactorGameTests.set;

/**
 * How light a core is, failures that keep running underneath others, countdowns that run at the reactor's pace,
 * live controls in a meltdown, the alarm mute and the Reactor Redstone Port.
 */
@GameTestHolder(MasteriBHE.MODID)
@PrefixGameTestTemplate(false)
public class ControlGameTests {
    /** Synced stat slots: the waiting failure's countdown, the mute. */
    private static final int SLOT_PENDING_TIMER = 33, SLOT_MUTED = 34;

    // ------------------------------------------------------------------ mass and stability

    /** At the bare ignition minimum the core is noticeably less stable than at the steady mass, all else equal. */
    @GameTest(template = ARENA, timeoutTicks = 400)
    public static void lightCoreIsLessStable(GameTestHelper helper) {
        ReactorCoreBlockEntity core = ignite(helper, true);
        long min = ReactorConfig.MIN_MASS_PER_STABILIZER.get();
        for (MassInputPortBlockEntity port : core.massPorts()) port.drain(port.getMass() - min);
        set(core, "stabilizerGrace", 0);
        core.getEnergy().generate(500_000_000L);
        helper.runAfterDelay(300, () -> {
            double stability = core.getStability();
            double expected = 100 - ReactorConfig.LIGHT_CORE_INSTABILITY.get();
            helper.assertTrue(Math.abs(stability - expected) < 5,
                    "a core at the ignition minimum should settle near " + expected + "%, is at " + stability);
            helper.succeed();
        });
    }

    // ------------------------------------------------------------------ stacked failures keep running

    /** A stall put underneath a pre-meltdown keeps counting down, and shows on the console. */
    @GameTest(template = ARENA, timeoutTicks = 100)
    public static void failureUnderneathKeepsCounting(GameTestHelper helper) {
        ReactorCoreBlockEntity core = ignite(helper, false);
        call(core, "enterDiscStall");
        set(core, "stability", 0.0); // hold the pre-meltdown
        call(core, "escalate", ReactorState.PRE_MELTDOWN, 90 * 20);
        expect(helper, core, ReactorState.PRE_MELTDOWN);
        int start = core.getData().get(SLOT_PENDING_TIMER);
        helper.assertTrue(start > 0, "the waiting stall should show its countdown");
        helper.runAfterDelay(60, () -> {
            int now = core.getData().get(SLOT_PENDING_TIMER);
            helper.assertTrue(now <= start - 2, "the stall underneath should keep counting: " + start + " s -> " + now + " s");
            helper.succeed();
        });
    }

    /** A stall that runs out underneath an ongoing pre-meltdown takes time off its countdown. */
    @GameTest(template = ARENA, timeoutTicks = 100)
    public static void failureRunningOutUnderneathCostsTime(GameTestHelper helper) {
        ReactorCoreBlockEntity core = ignite(helper, false);
        call(core, "enterDiscStall");
        set(core, "stateTimer", 3); // the stall is about to run out once it's underneath
        set(core, "stability", 0.0);
        call(core, "escalate", ReactorState.PRE_MELTDOWN, 90 * 20);
        helper.runAfterDelay(6, () -> {
            expect(helper, core, ReactorState.PRE_MELTDOWN);
            int timer = get(core, "stateTimer");
            int penalty = ReactorConfig.UNATTENDED_PENALTY_SECONDS.get() * 20;
            helper.assertTrue(timer <= 90 * 20 - penalty, "the countdown should lose " + penalty + " ticks, has " + timer);
            ArrayDeque<?> waiting = get(core, "suspended");
            helper.assertTrue(waiting.size() == 1, "the stall should still wait underneath");
            helper.succeed();
        });
    }

    /** A pre-meltdown that runs out underneath a stall starts the meltdown. */
    @GameTest(template = ARENA, timeoutTicks = 100)
    public static void preMeltdownRunningOutUnderneathMeltsDown(GameTestHelper helper) {
        ReactorCoreBlockEntity core = ignite(helper, false);
        set(core, "stability", 0.0);
        helper.runAfterDelay(2, () -> {
            expect(helper, core, ReactorState.PRE_MELTDOWN);
            set(core, "stateTimer", 3);
            call(core, "enterDiscStall"); // the pre-meltdown goes underneath with 3 ticks left
            expect(helper, core, ReactorState.DISC_STALL);
        });
        helper.runAfterDelay(8, () -> {
            expect(helper, core, ReactorState.MELTDOWN_1);
            call(core, "enterState", ReactorState.OFFLINE, 0);
            helper.succeed();
        });
    }

    /** A desync waiting underneath can be realigned while it waits. */
    @GameTest(template = ARENA, timeoutTicks = 100)
    public static void faultUnderneathCanBeFixed(GameTestHelper helper) {
        ReactorCoreBlockEntity core = build(helper, false);
        core.fillForTesting();
        call(core, "startIgnitionFault");
        set(core, "fault", Fault.STABILIZER_DESYNC);
        set(core, "faultMask", 1 << Direction.NORTH.get2DDataValue());
        set(core, "stability", 0.0);
        call(core, "escalate", ReactorState.PRE_MELTDOWN, 90 * 20);
        expect(helper, core, ReactorState.PRE_MELTDOWN);
        BlockPos emitter = core.getBlockPos().relative(Direction.NORTH, ReactorStructure.EMITTER_DISTANCE);
        helper.assertTrue(core.realignEmitter(emitter) == FixResult.ALL_FIXED, "the waiting desync should realign");
        helper.assertTrue(core.getData().get(29) == 0, "the waiting fault should have no stabilizers left to fix");
        call(core, "enterState", ReactorState.OFFLINE, 0);
        helper.succeed();
    }

    // ------------------------------------------------------------------ countdown speed and meltdown controls

    /** A reactor in a bad way loses more than a second of countdown a second; one held steady, less. */
    @GameTest(template = ARENA, timeoutTicks = 100)
    public static void countdownFollowsTheReactor(GameTestHelper helper) {
        ReactorCoreBlockEntity core = ignite(helper, false);
        call(core, "enterState", ReactorState.PRE_MELTDOWN, 90 * 20);
        set(core, "stability", 2.0);
        set(core, "stress", 95.0);
        double bad = call(core, "countdownRate");
        set(core, "stability", 100.0);
        set(core, "stress", 0.0);
        double steady = call(core, "countdownRate");
        helper.assertTrue(bad > 1.5, "a failing reactor should count down fast, rate " + bad);
        helper.assertTrue(steady < 1, "a steady one should count down slower, rate " + steady);
        set(core, "stability", 2.0);
        set(core, "stress", 95.0);
        int start = get(core, "stateTimer");
        helper.runAfterDelay(20, () -> {
            int lost = start - (int) get(core, "stateTimer");
            helper.assertTrue(lost >= 30, "20 ticks in a bad way should take 30+ ticks off the timer, took " + lost);
            call(core, "enterState", ReactorState.OFFLINE, 0);
            helper.succeed();
        });
    }

    /** In a meltdown the offset and laser still work, SCRAM cuts them, and neither shutdown nor SCRAM ends it. */
    @GameTest(template = ARENA)
    public static void controlsStayLiveInMeltdown(GameTestHelper helper) {
        ReactorCoreBlockEntity core = ignite(helper, false);
        call(core, "enterState", ReactorState.MELTDOWN_1, 1200);
        core.handleButton(null, ReactorCoreBlockEntity.BUTTON_OFFSET_UP);
        core.handleButton(null, ReactorCoreBlockEntity.BUTTON_LASER_UP);
        helper.assertTrue((int) get(core, "targetOffset") == 1, "the offset should still be adjustable");
        helper.assertTrue((int) get(core, "laserPower") == 10, "the laser should still be adjustable");
        core.handleButton(null, ReactorCoreBlockEntity.BUTTON_SCRAM);
        helper.assertTrue((int) get(core, "targetOffset") == 0 && (int) get(core, "laserPower") == 0, "SCRAM should cut both");
        expect(helper, core, ReactorState.MELTDOWN_1);
        core.handleButton(null, ReactorCoreBlockEntity.BUTTON_SHUTDOWN);
        expect(helper, core, ReactorState.MELTDOWN_1);
        call(core, "enterState", ReactorState.OFFLINE, 0);
        helper.succeed();
    }

    // ------------------------------------------------------------------ alarm mute

    /** Mute silences the alarm, through new alarms too, until it's pressed again. */
    @GameTest(template = ARENA)
    public static void muteLastsUntilTurnedBackOn(GameTestHelper helper) {
        ReactorCoreBlockEntity core = ignite(helper, false);
        call(core, "enterDiscStall");
        core.handleButton(null, ReactorCoreBlockEntity.BUTTON_MUTE);
        helper.assertTrue(core.isAlarmMuted() && core.getData().get(SLOT_MUTED) == 1, "the alarm should be muted");
        call(core, "escalate", ReactorState.PRE_MELTDOWN, 90 * 20);
        helper.assertTrue(core.isAlarmMuted(), "a new alarm shouldn't unmute it");
        core.handleButton(null, ReactorCoreBlockEntity.BUTTON_MUTE);
        helper.assertFalse(core.isAlarmMuted(), "pressing it again turns the alarm back on");
        call(core, "enterState", ReactorState.OFFLINE, 0);
        helper.succeed();
    }

    // ------------------------------------------------------------------ liquids

    /** A pool of water inside the ring is drained into the black hole, and its mass added. */
    @GameTest(template = ARENA, timeoutTicks = 200)
    public static void blackHoleDrainsWater(GameTestHelper helper) {
        ReactorCoreBlockEntity core = ignite(helper, false);
        ServerLevel level = helper.getLevel();
        // A 3 x 3 basin of glass (which the pull also takes, but only once it's uncovered) with water in it.
        BlockPos middle = core.getBlockPos().offset(6, -1, 0);
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                level.setBlock(middle.offset(dx, -1, dz), Blocks.GLASS.defaultBlockState(), Block.UPDATE_ALL);
                boolean rim = Math.abs(dx) == 2 || Math.abs(dz) == 2;
                level.setBlock(middle.offset(dx, 0, dz), rim ? Blocks.GLASS.defaultBlockState() : Blocks.WATER.defaultBlockState(), Block.UPDATE_ALL);
            }
        }
        long before = core.massPorts().stream().mapToLong(MassInputPortBlockEntity::getMass).sum();
        helper.succeedWhen(() -> {
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    helper.assertTrue(!level.getFluidState(middle.offset(dx, 0, dz)).isSource(), "the water should be drained");
                }
            }
            long after = core.massPorts().stream().mapToLong(MassInputPortBlockEntity::getMass).sum();
            helper.assertTrue(after >= before + 9L * ReactorConfig.FLUID_MASS.get(), "the water's mass should be added");
        });
    }

    /** Liquid flowing back into a spot drained moments ago is worth nothing; the memory survives a save and reload. */
    @GameTest(template = ARENA)
    public static void refilledLiquidIsNotFuelAgain(GameTestHelper helper) {
        ReactorCoreBlockEntity core = ignite(helper, false);
        BlockPos spot = core.getBlockPos().offset(6, -1, 0), other = spot.east();
        long first = call(core, "liquidMass", spot);
        long again = call(core, "liquidMass", spot);
        long elsewhere = call(core, "liquidMass", other);
        helper.assertTrue(first == ReactorConfig.FLUID_MASS.get(), "a first drain should be worth fluidMass, was " + first);
        helper.assertTrue(again == ReactorConfig.REFILL_FLUID_MASS.get(), "a refill should be worth refillFluidMass, was " + again);
        helper.assertTrue(elsewhere == ReactorConfig.FLUID_MASS.get(), "a new spot should still count, was " + elsewhere);

        ServerLevel level = helper.getLevel();
        net.minecraft.nbt.CompoundTag saved = core.saveWithFullMetadata(level.registryAccess());
        ReactorCoreBlockEntity copy = (ReactorCoreBlockEntity) net.minecraft.world.level.block.entity.BlockEntity.loadStatic(
                core.getBlockPos(), core.getBlockState(), saved, level.registryAccess());
        copy.setLevel(level);
        long afterReload = call(copy, "liquidMass", spot);
        helper.assertTrue(afterReload == ReactorConfig.REFILL_FLUID_MASS.get(), "the drained spots should survive a reload, refill was worth " + afterReload);
        helper.succeed();
    }

    // ------------------------------------------------------------------ redstone port

    /** On the stability channel the port puts out the same 0-15 as a comparator would. */
    @GameTest(template = ARENA, timeoutTicks = 60)
    public static void redstonePortReadsStability(GameTestHelper helper) {
        ReactorCoreBlockEntity core = ignite(helper, false);
        ReactorRedstonePortBlockEntity port = redstonePort(helper, core);
        set(core, "stability", 60.0);
        helper.runAfterDelay(10, () -> {
            int expected = (int) Math.round(core.getStability() / 100 * 15);
            helper.assertTrue(port.getSignal() == expected, "signal should be " + expected + ", is " + port.getSignal());
            BlockPos pos = port.getBlockPos();
            int seen = helper.getLevel().getSignal(pos, Direction.WEST); // as the block east of it sees it
            helper.assertTrue(seen == expected, "the block next to it should see " + expected + ", sees " + seen);
            set(port, "channel", RedstoneChannel.ALARM);
        });
        helper.runAfterDelay(20, () -> {
            helper.assertTrue(port.getSignal() == 0, "no alarm, no signal");
            call(core, "enterDiscStall");
        });
        helper.runAfterDelay(30, () -> {
            helper.assertTrue(port.getSignal() == 15, "the alarm channel should be on in a stall");
            helper.succeed();
        });
    }

    /** On the vent channel, one redstone pulse arms the lance and a second fires it. */
    @GameTest(template = ARENA, timeoutTicks = 60)
    public static void redstonePortFiresTheLance(GameTestHelper helper) {
        ReactorCoreBlockEntity core = ignite(helper, false);
        VentingLance.build(helper.getLevel(), core.getBlockPos());
        call(core, "findLance");
        ReactorRedstonePortBlockEntity port = redstonePort(helper, core);
        set(port, "channel", RedstoneChannel.VENT_CONTROL);
        ServerLevel level = helper.getLevel();
        BlockPos power = port.getBlockPos().east();
        level.setBlock(power, Blocks.REDSTONE_BLOCK.defaultBlockState(), Block.UPDATE_ALL);
        helper.runAfterDelay(2, () -> {
            helper.assertTrue(core.isVentArmed(), "the first pulse should arm the lance");
            level.setBlock(power, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        });
        helper.runAfterDelay(4, () -> level.setBlock(power, Blocks.REDSTONE_BLOCK.defaultBlockState(), Block.UPDATE_ALL));
        helper.runAfterDelay(6, () -> {
            expect(helper, core, ReactorState.OFFLINE);
            helper.succeed();
        });
    }

    /** A Redstone Port outside the ring (clear of the black hole's pull), linked to the core. */
    private static ReactorRedstonePortBlockEntity redstonePort(GameTestHelper helper, ReactorCoreBlockEntity core) {
        ServerLevel level = helper.getLevel();
        BlockPos pos = core.getBlockPos().offset(20, 0, 20);
        level.setBlock(pos, ModBlocks.REACTOR_REDSTONE_PORT.get().defaultBlockState(), Block.UPDATE_ALL);
        if (!(level.getBlockEntity(pos) instanceof ReactorRedstonePortBlockEntity port)) throw new IllegalStateException("no redstone port");
        helper.assertTrue(port.linkedCore() == core, "the port should link to the core");
        return port;
    }
}
