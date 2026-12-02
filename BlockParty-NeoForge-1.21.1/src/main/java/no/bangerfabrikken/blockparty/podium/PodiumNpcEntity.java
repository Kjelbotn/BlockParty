package no.bangerfabrikken.blockparty.podium;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EntityType;
import com.mojang.authlib.GameProfile;
import com.mojang.authlib.properties.Property;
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
    private static final EntityDataAccessor<String> SKIN_TEXTURE =
            SynchedEntityData.defineId(PodiumNpcEntity.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<String> SKIN_SIGNATURE =
            SynchedEntityData.defineId(PodiumNpcEntity.class, EntityDataSerializers.STRING);

    public PodiumNpcEntity(EntityType<? extends PathfinderMob> type, Level level) {
        super(type, level);
        setNoAi(true);
        setNoGravity(true);
        setInvulnerable(true);
        setSilent(true);
        setPersistenceRequired();
        noPhysics = true;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(PLAYER_ID, Optional.empty());
        builder.define(PLAYER_NAME, "");
        builder.define(SKIN_TEXTURE, "");
        builder.define(SKIN_SIGNATURE, "");
    }

    public void setPlayerProfile(GameProfile profile) {
        entityData.set(PLAYER_ID, Optional.ofNullable(profile == null ? null : profile.getId()));
        entityData.set(PLAYER_NAME, profile == null ? "" : profile.getName());
        String texture = "";
        String signature = "";
        if (profile != null) {
            var properties = profile.getProperties().get("textures");
            if (!properties.isEmpty()) {
                Property property = properties.iterator().next();
                texture = property.value();
                signature = property.hasSignature() ? property.signature() : "";
            }
        }
        entityData.set(SKIN_TEXTURE, texture);
        entityData.set(SKIN_SIGNATURE, signature);
    }

    public UUID getPlayerId() { return entityData.get(PLAYER_ID).orElse(null); }
    public String getPlayerName() { return entityData.get(PLAYER_NAME); }
    public String getSkinTexture() { return entityData.get(SKIN_TEXTURE); }
    public String getSkinSignature() { return entityData.get(SKIN_SIGNATURE); }

    public GameProfile getSkinProfile() {
        UUID uuid = getPlayerId();
        if (uuid == null) return null;
        GameProfile profile = new GameProfile(uuid, getPlayerName());
        String texture = getSkinTexture();
        if (!texture.isBlank()) {
            String signature = getSkinSignature();
            profile.getProperties().put("textures", signature.isBlank()
                    ? new Property("textures", texture)
                    : new Property("textures", texture, signature));
        }
        return profile;
    }

    @Override
    protected void registerGoals() { }

    @Override
    public void tick() {
        super.tick();
        setDeltaMovement(Vec3.ZERO);
        setNoGravity(true);
        setPersistenceRequired();
        noPhysics = true;
    }

    /** Friendly name shown in the target HUD when a player points at the podium NPC. */
    @Override
    public Component getName() {
        return Component.literal("BlockParty");
    }

    /** The podium uses its own two-line text display; never show the entity type nameplate. */
    @Override
    public boolean shouldShowName() { return false; }

    @Override
    public boolean removeWhenFarAway(double distanceToClosestPlayer) { return false; }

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
        tag.putString("BlockPartySkinTexture", getSkinTexture());
        tag.putString("BlockPartySkinSignature", getSkinSignature());
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        entityData.set(PLAYER_ID, tag.hasUUID("BlockPartyPlayerId") ? Optional.of(tag.getUUID("BlockPartyPlayerId")) : Optional.empty());
        entityData.set(PLAYER_NAME, tag.getString("BlockPartyPlayerName"));
        entityData.set(SKIN_TEXTURE, tag.getString("BlockPartySkinTexture"));
        entityData.set(SKIN_SIGNATURE, tag.getString("BlockPartySkinSignature"));
        setNoAi(true);
        setNoGravity(true);
        setInvulnerable(true);
        setSilent(true);
        setPersistenceRequired();
        noPhysics = true;
    }
}
