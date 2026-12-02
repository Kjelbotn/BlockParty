package no.bangerfabrikken.blockparty.podium;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.UUID;

/** A stationary, non-interactive player-shaped podium NPC. */
public final class PodiumNpcEntity extends PathfinderMob {
    private UUID playerId;
    private String playerName = "";

    public PodiumNpcEntity(EntityType<? extends PathfinderMob> type, Level level) {
        super(type, level);
        setNoAi(true);
        setNoGravity(true);
        setInvulnerable(true);
        setSilent(true);
        noPhysics = true;
    }

    public void setPlayerProfile(UUID uuid, String name) {
        this.playerId = uuid;
        this.playerName = name == null ? "" : name;
    }

    public UUID getPlayerId() { return playerId; }
    public String getPlayerName() { return playerName; }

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
    protected void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        if (playerId != null) tag.putUUID("BlockPartyPlayerId", playerId);
        tag.putString("BlockPartyPlayerName", playerName);
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        playerId = tag.hasUUID("BlockPartyPlayerId") ? tag.getUUID("BlockPartyPlayerId") : null;
        playerName = tag.getString("BlockPartyPlayerName");
        setNoAi(true);
        setNoGravity(true);
        setInvulnerable(true);
        setSilent(true);
        noPhysics = true;
    }
}
