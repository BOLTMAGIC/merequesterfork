package com.almostreliable.merequester.requester;

import appeng.api.config.Actionable;
import appeng.api.networking.GridFlags;
import appeng.api.networking.IGrid;
import appeng.api.networking.IGridNode;
import appeng.api.networking.crafting.ICraftingLink;
import appeng.api.networking.crafting.ICraftingRequester;
import appeng.api.networking.security.IActionSource;
import appeng.api.networking.storage.IStorageWatcherNode;
import appeng.api.networking.ticking.IGridTickable;
import appeng.api.networking.ticking.TickRateModulation;
import appeng.api.networking.ticking.TickingRequest;
import appeng.api.orientation.BlockOrientation;
import appeng.api.stacks.AEKey;
import appeng.api.storage.StorageHelper;
import appeng.blockentity.grid.AENetworkBlockEntity;
import appeng.me.helpers.MachineSource;
import appeng.util.SettingsFrom;
import com.almostreliable.merequester.MERequester;
import com.almostreliable.merequester.Utils;
import com.almostreliable.merequester.platform.Platform;
import com.almostreliable.merequester.requester.abstraction.RequestHost;
import com.almostreliable.merequester.requester.status.LinkState;
import com.almostreliable.merequester.requester.status.RequestStatus;
import com.almostreliable.merequester.requester.status.StatusState;
import com.google.common.collect.ImmutableSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Objects;

public class RequesterBlockEntity extends AENetworkBlockEntity implements RequestHost, IGridTickable, ICraftingRequester {

    // serialization IDs
    private static final String REQUESTS_ID = "requests";
    private static final String REQUEST_STATUS_ID = "request_status";
    private static final String STORAGE_MANAGER_ID = "storage_manager";

    private final Requests requests;
    private final StatusState[] requestStatus;
    private final StorageManager storageManager;
    private final IActionSource actionSource;

    @Nullable private Component cachedTerminalName;
    private boolean cachedActive;
    private boolean activeDirty = true;
    @Nullable private ImmutableSet<ICraftingLink> cachedRequestedJobs;

    private TickRateModulation currentTickRate = TickRateModulation.IDLE;
    private boolean sleeping;

    public RequesterBlockEntity(BlockEntityType<?> blockEntityType, BlockPos pos, BlockState blockState) {
        super(blockEntityType, pos, blockState);
        requests = new Requests(this);
        requestStatus = new StatusState[Platform.getRequestLimit()];
        Arrays.fill(requestStatus, StatusState.IDLE);
        storageManager = new StorageManager(this);
        actionSource = new MachineSource(this);
        getMainNode().setExposedOnSides(getExposedSides())
            .addService(IGridTickable.class, this)
            .addService(ICraftingRequester.class, this)
            .addService(IStorageWatcherNode.class, storageManager)
            .setIdlePowerUsage(Platform.getIdleEnergy());
        if (Platform.requireChannel()) {
            getMainNode().setFlags(GridFlags.REQUIRE_CHANNEL);
        }
    }

    @Override
    public void loadTag(CompoundTag tag) {
        super.loadTag(tag);
        if (tag.contains(REQUESTS_ID)) requests.deserialize(tag.getCompound(REQUESTS_ID));
        if (tag.contains(REQUEST_STATUS_ID)) deserializeStatus(tag.getCompound(REQUEST_STATUS_ID));
        if (tag.contains(STORAGE_MANAGER_ID)) storageManager.deserialize(tag.getCompound(STORAGE_MANAGER_ID));
    }

    @Override
    public void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        tag.put(REQUESTS_ID, requests.serialize());
        tag.put(REQUEST_STATUS_ID, serializeStatus());
        tag.put(STORAGE_MANAGER_ID, storageManager.serialize());
    }

    @Override
    public void importSettings(SettingsFrom mode, CompoundTag input, @Nullable Player player) {
        super.importSettings(mode, input, player);
        if (mode == SettingsFrom.MEMORY_CARD) {
            if (input.contains(REQUESTS_ID)) requests.deserialize(input.getCompound(REQUESTS_ID));
        }
        cachedTerminalName = null;
    }

    @Override
    public void exportSettings(SettingsFrom mode, CompoundTag output, @Nullable Player player) {
        super.exportSettings(mode, output, player);
        if (mode == SettingsFrom.MEMORY_CARD) {
            output.put(REQUESTS_ID, requests.serialize());
        }
    }

    @Override
    public void onReady() {
        getMainNode().setExposedOnSides(getExposedSides());
        super.onReady();
    }

    @Override
    public TickingRequest getTickingRequest(IGridNode node) {
        return new TickingRequest(
            Platform.getMinTickRate(),
            Platform.getMaxTickRate(),
            sleeping,
            true
        );
    }

    @Override
    public TickRateModulation tickingRequest(IGridNode node, int ticksSinceLastCall) {
        if (level == null || level.isClientSide || !getMainNode().isActive()) return TickRateModulation.SLEEP;
        if (handleRequests()) setChanged();
        return currentTickRate;
    }

    @Override
    public void requestChanged(int index) {
        storageManager.clear(index);
        sleeping = false;
        alertDevice();
        saveChanges();
    }

    @Override
    public Requests getRequests() {
        return requests;
    }

    @Override
    public Component getTerminalName() {
        if (cachedTerminalName == null) {
            cachedTerminalName = hasCustomName() ?
                Objects.requireNonNull(getCustomName()) :
                Utils.translate("block", MERequester.REQUESTER_ID);
        }
        return cachedTerminalName;
    }

    @Override
    public void onOrientationChanged(BlockOrientation orientation) {
        super.onOrientationChanged(orientation);
        cachedTerminalName = null;
        getMainNode().setExposedOnSides(getExposedSides());
    }

    @Override
    public void addAdditionalDrops(Level level, BlockPos pos, List<ItemStack> drops) {
        super.addAdditionalDrops(level, pos, drops);
        storageManager.addDrops(drops);
    }

    private void deserializeStatus(CompoundTag tag) {
        for (var i = 0; i < requestStatus.length; i++) {
            if (tag.contains(String.valueOf(i))) {
                var stateTag = tag.getCompound(String.valueOf(i));
                var link = StorageHelper.loadCraftingLink(stateTag, this);
                requestStatus[i] = new LinkState(link);
            }
        }
        cachedRequestedJobs = null;
    }

    private CompoundTag serializeStatus() {
        var tag = new CompoundTag();
        for (var i = 0; i < requestStatus.length; i++) {
            var state = requestStatus[i];
            if (state instanceof LinkState cls) {
                var stateTag = new CompoundTag();
                cls.link().writeToNBT(stateTag);
                tag.put(String.valueOf(i), stateTag);
            }
        }
        return tag;
    }

    private boolean handleRequests() {
        var changed = false;

        var tickRateModulation = TickRateModulation.SLEEP;
        for (var i = 0; i < requestStatus.length; i++) {
            var state = requestStatus[i];
            var result = handleRequest(i);
            if (!Objects.equals(state, result)) {
                changed = true;
            }
            var resultTickRateModulation = result.getTickRateModulation();
            if (resultTickRateModulation.ordinal() > tickRateModulation.ordinal()) {
                tickRateModulation = resultTickRateModulation;
            }

            updateRequestStatus(i, result);
        }

        // stay awake when something changed, so a canceled or finished job is re-evaluated next tick
        sleeping = !changed && tickRateModulation == TickRateModulation.SLEEP;
        currentTickRate = sleeping ? TickRateModulation.SLEEP : TickRateModulation.IDLE;
        return changed;
    }

    private StatusState handleRequest(int slot) {
        var state = requestStatus[slot];
        updateRequestStatus(slot, state.handle(this, slot));
        if (requestStatus[slot].type() != RequestStatus.IDLE && !Objects.equals(requestStatus[slot], state)) {
            return handleRequest(slot);
        }

        return requestStatus[slot];
    }

    private void updateRequestStatus(int slot, StatusState state) {
        var old = requestStatus[slot];
        requestStatus[slot] = state;
        if ((old instanceof LinkState) != (state instanceof LinkState)) {
            cachedRequestedJobs = null;
        }
        if (state.type().translateToClient() != requests.get(slot).getClientStatus()) {
            requests.get(slot).setClientStatus(state.type().translateToClient());
            activeDirty = true;
            markForUpdate();
        }
    }

    private EnumSet<Direction> getExposedSides() {
        var exposedSides = EnumSet.allOf(Direction.class);
        exposedSides.remove(getFront());
        return exposedSides;
    }

    boolean isActive() {
        if (activeDirty) {
            cachedActive = false;
            for (var state : requestStatus) {
                if (state.type().translateToClient() != RequestStatus.IDLE) {
                    cachedActive = true;
                    break;
                }
            }
            activeDirty = false;
        }
        return cachedActive;
    }

    public IGrid getMainNodeGrid() {
        var grid = getMainNode().getGrid();
        Objects.requireNonNull(grid, "RequesterBlockEntity was not fully initialized - Grid is null");
        return grid;
    }

    public StorageManager getStorageManager() {
        return storageManager;
    }

    public IActionSource getActionSource() {
        return actionSource;
    }

    @Override
    public ImmutableSet<ICraftingLink> getRequestedJobs() {
        if (cachedRequestedJobs == null) {
            ImmutableSet.Builder<ICraftingLink> builder = ImmutableSet.builder();
            for (var state : requestStatus) {
                if (state instanceof LinkState cls) builder.add(cls.link());
            }
            cachedRequestedJobs = builder.build();
        }
        return cachedRequestedJobs;
    }

    @Override
    public long insertCraftedItems(ICraftingLink link, AEKey what, long amount, Actionable mode) {
        for (var i = 0; i < requestStatus.length; i++) {
            var state = requestStatus[i];
            if (state instanceof LinkState cls && cls.link().equals(link)) {
                if (mode != Actionable.SIMULATE) storageManager.get(i).update(what, amount);
                return amount;
            }
        }
        // the slot was reset or changed while the job was still running
        return 0;
    }

    @Override
    public void jobStateChange(ICraftingLink link) {
        for (var i = 0; i < requestStatus.length; i++) {
            if (requestStatus[i] instanceof LinkState cls && cls.link().equals(link)) {
                storageManager.invalidate(i);
                sleeping = false;
                alertDevice();
                return;
            }
        }
        // the job finished or was canceled without a matching slot, refresh everything
        storageManager.invalidateAll();
        sleeping = false;
        alertDevice();
    }

    private void alertDevice() {
        var node = getMainNode();
        node.ifPresent(grid -> {
            if (node.isActive()) grid.getTickManager().alertDevice(node.getNode());
        });
    }

    public void wake() {
        sleeping = false;
        alertDevice();
    }

    public long getSortValue() {
        return (long) worldPosition.getZ() << 24 ^ (long) worldPosition.getX() << 8 ^ worldPosition.getY();
    }
}
