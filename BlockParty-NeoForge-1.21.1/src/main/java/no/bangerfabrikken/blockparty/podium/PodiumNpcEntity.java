package no.bangerfabrikken.blockparty.podium;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.Optional;
import java.util.UUID;

/** A stationary, non-interactive player-shaped podium NPC. */
public final class PodiumNpcEntity extends PathfinderMob {
    private static final EntityDataAccessor<Optional<UUID>> PLAYER_ID =
            SynchedEntityData.defineId(PodiumNpcEntity.class, EntityDataSerializers.OPTIONAL_UUID);
    private static final EntityDataAccessor<String> PLAYER_NAME =
            SynchedEntityData.defineId(PodiumNpcEntity.class, EntityDataSerializers.STRING);

    public PodiumNpcEntity(EntityType<? extends PathfinderMob> type, Level level) {
        super(type, level);
        setNoAi(true);
        setNoGravity(true);
        setInvulnerable(true);
        setSilent(true);
        noPhysics = true;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(PLAYER_ID, Optional.empty());
        builder.define(PLAYER_NAME, "");
    }

    public void setPlayerProfile(UUID uuid, String name) {
        entityData.set(PLAYER_ID, Optional.ofNullable(uuid));
        entityData.set(PLAYER_NAME, name == null ? "" : name);
    }

    public UUID getPlayerId() { return entityData.get(PLAYER_ID).orElse(null); }
    public String getPlayerName() { return entityData.get(PLAYER_NAME); }

    @Override
    protected void registerGoals() { }

    @Override
    public void tick() {
        super.tick();
        setDeltaMovement(Vec3.ZERO);
        setNoGravity(true);
        noPhysics = true;
    }

    @Override
    public boolean isPushable() { return false; }

    @Override
    public boolean canBeCollidedWith() { return false; }

    @Override
    public boolean isPickable() { return false; }

    @Override
    public boolean isAttackable() { return false; }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        UUID uuid = getPlayerId();
        if (uuid != null) tag.putUUID("BlockPartyPlayerId", uuid);
        tag.putString("BlockPartyPlayerName", getPlayerName());
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        setPlayerProfile(tag.hasUUID("BlockPartyPlayerId") ? tag.getUUID("BlockPartyPlayerId") : null,
                tag.getString("BlockPartyPlayerName"));
        setNoAi(true);
        setNoGravity(true);
        setInvulnerable(true);
        setSilent(true);
        noPhysics = true;
    }
}
