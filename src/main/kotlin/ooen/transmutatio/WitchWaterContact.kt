package ooen.transmutatio

import com.google.gson.stream.JsonReader
import com.google.gson.stream.JsonToken
import net.minecraft.entity.EntityAgeable
import net.minecraft.entity.EntityList
import net.minecraft.entity.EntityLiving
import net.minecraft.entity.EntityLivingBase
import net.minecraft.entity.SharedMonsterAttributes
import net.minecraft.entity.monster.EntityZombie
import net.minecraft.entity.passive.EntityAnimal
import net.minecraft.entity.passive.EntityHorse
import net.minecraft.entity.player.EntityPlayer
import net.minecraft.item.Item
import net.minecraft.item.ItemStack
import net.minecraft.nbt.NBTTagCompound
import net.minecraft.potion.Potion
import net.minecraft.potion.PotionEffect
import net.minecraft.util.DamageSource
import net.minecraft.world.World
import ooen.core.OoenAchievement
import ooen.core.OoenAchievements
import ooen.core.data.DataDirectory
import ooen.core.data.DataSource
import ooen.core.data.EntryHeader
import ooen.core.data.RefResolver
import ooen.core.data.StagedRegistry
import ooen.core.data.StreamingJson
import ooen.core.data.StreamingJson.nextDoubleFinite
import ooen.core.data.StreamingJson.nextFloatFinite
import ooen.core.data.StreamingJson.nextIntExact
import ooen.core.data.StreamingJson.nextStringList

private const val WITCH_WATER_CONTACT_RESOURCE = "/ooen/transmutatio/witch_water_contact.json"
private const val REFRESH_INTERVAL = 20
private const val MAX_POTION_LEVEL = Byte.MAX_VALUE + 1

// Compiled NBT predicate/mutation: zero Gson JsonElement retention at runtime.
private class NbtField(
    val key: String,
    val isBool: Boolean,
    val intValue: Int,
) {
    val boolValue: Boolean
        get() = intValue != 0
}

private class TransformAction(
    val targets: Array<String>,
    val tags: Array<NbtField>,
    val copy: Array<String>,
    val heldItem: Item?,
    val attackDamage: Double?,
) {
    val isEmpty: Boolean
        get() = targets.isEmpty() && tags.isEmpty()
}

private class ContactRule(
    val entity: String?,
    val group: Class<out EntityLivingBase>?,
    val match: Array<NbtField>,
    val transform: TransformAction,
    val damage: Float?,
    val effects: Array<PotionEffect>,
) {
    init {
        require((entity == null) != (group == null)) { "Specify one entity or group" }
        require(
            listOf(!transform.isEmpty, damage != null, effects.isNotEmpty()).count { it } == 1
        ) {
            "Specify one transformation, damage, or potion effect list"
        }
        require(damage == null || (damage.isFinite() && damage > 0)) { "Invalid damage" }
    }
}

internal object WitchWaterContact {
    private var byEntity = emptyMap<String, Array<ContactRule>>()
    private var groupRules = emptyArray<ContactRule>()

    fun load() {
        val potions = Potion.potionTypes.filterNotNull().associateBy(Potion::getName)
        val staged = StagedRegistry<ContactRule>()
        for (source in
            DataDirectory.directorySources(
                "registries/witch_water_contact",
                listOf(WITCH_WATER_CONTACT_RESOURCE),
            )) {
            readContactSource(source, potions, staged)
        }
        val entityMap = hashMapOf<String, MutableList<ContactRule>>()
        val groups = mutableListOf<ContactRule>()
        for (rule in staged.activeValues()) {
            if (rule.entity != null) {
                entityMap.getOrPut(rule.entity, ::mutableListOf).add(rule)
            } else {
                groups.add(rule)
            }
        }
        byEntity = entityMap.mapValues { it.value.toTypedArray() }
        groupRules = groups.toTypedArray()
        RefResolver.logMemoryStats(
            "witch_water_contact",
            mapOf("entities" to byEntity.size, "groupRules" to groupRules.size),
        )
    }

    fun apply(
        world: World,
        entity: EntityLivingBase,
    ) {
        val name = EntityList.getEntityString(entity)
        val sourceTag = lazy { NBTTagCompound().also(entity::writeEntityToNBT) }
        val specific = name?.let(byEntity::get)
        if (
            specific != null && ContactApplier.applyFirstMatch(specific, world, entity, sourceTag)
        ) {
            return
        }
        ContactApplier.applyFirstMatch(groupRules, world, entity, sourceTag)
    }
}

private class ContactRow(private val potions: Map<String, Potion>) {
    val header = EntryHeader()
    var entity: String? = null
    var group: Class<out EntityLivingBase>? = null
    var match = emptyArray<NbtField>()
    var targets = emptyArray<String>()
    var tags = emptyArray<NbtField>()
    var copy = emptyArray<String>()
    var heldItem: Item? = null
    var attackDamage: Double? = null
    var damage: Float? = null
    var effects = emptyArray<PotionEffect>()

    fun readField(
        name: String,
        reader: JsonReader,
    ) {
        if (header.tryReadField(name, reader)) return
        when (name) {
            "entity" -> entity = reader.nextString()
            "group" -> group = parseContactGroup(reader.nextString())
            "match" -> match = readNbtFields(reader)
            "transform" -> targets = reader.nextStringList().toTypedArray()
            "set" -> tags = readNbtFields(reader)
            "copy" -> copy = reader.nextStringList().toTypedArray()
            "heldItem" -> heldItem = resolveHeldItem(reader.nextString())
            "attackDamage" -> attackDamage = reader.nextDoubleFinite()
            "damage" -> damage = reader.nextFloatFinite()
            "effects" -> effects = readEffects(reader, potions)
            else -> reader.skipValue()
        }
    }

    fun toRule(): ContactRule =
        ContactRule(
            entity = entity,
            group = group,
            match = match,
            transform = TransformAction(targets, tags, copy, heldItem, attackDamage),
            damage = damage,
            effects = effects,
        )
}

private fun readContactSource(
    source: DataSource,
    potions: Map<String, Potion>,
    staged: StagedRegistry<ContactRule>,
) {
    StreamingJson.forEachObjectInArray(source) { _, reader ->
        val row = ContactRow(potions)
        while (reader.hasNext()) row.readField(reader.nextName(), reader)
        if (row.header.disabled) {
            staged.disable(row.header.id)
            return@forEachObjectInArray
        }
        if (row.header.shouldLoad()) staged.put(row.header.id, row.toRule())
    }
}

private fun parseContactGroup(name: String): Class<out EntityLivingBase> =
    when (name) {
        "animal" -> EntityAnimal::class.java
        "player" -> EntityPlayer::class.java
        else -> throw IllegalArgumentException("Unknown group: $name")
    }

private fun resolveHeldItem(ref: String): Item =
    requireNotNull(RefResolver.resolveItem(ref)?.item) { "Unknown held item: $ref" }

private fun readNbtFields(reader: JsonReader): Array<NbtField> {
    val list = mutableListOf<NbtField>()
    reader.beginObject()
    while (reader.hasNext()) {
        val key = reader.nextName()
        when (reader.peek()) {
            JsonToken.BOOLEAN -> {
                list.add(NbtField(key, isBool = true, if (reader.nextBoolean()) 1 else 0))
            }

            JsonToken.NUMBER -> {
                list.add(NbtField(key, isBool = false, reader.nextIntExact()))
            }

            else -> {
                reader.skipValue()
                throw IllegalArgumentException("Invalid NBT field: $key")
            }
        }
    }
    reader.endObject()
    return list.toTypedArray()
}

private fun readEffects(
    reader: JsonReader,
    potions: Map<String, Potion>,
): Array<PotionEffect> {
    val list = mutableListOf<PotionEffect>()
    reader.beginArray()
    while (reader.hasNext()) list.add(readSingleEffect(reader, potions))
    reader.endArray()
    return list.toTypedArray()
}

private fun readSingleEffect(
    reader: JsonReader,
    potions: Map<String, Potion>,
): PotionEffect {
    reader.beginObject()
    var name: String? = null
    var ticks: Int? = null
    var level: Int? = null
    while (reader.hasNext()) {
        when (reader.nextName()) {
            "potion" -> name = reader.nextString()
            "ticks" -> ticks = reader.nextIntExact()
            "level" -> level = reader.nextIntExact()
            else -> reader.skipValue()
        }
    }
    reader.endObject()
    val potionName = requireNotNull(name) { "Missing potion name" }
    val potion = requireNotNull(potions[potionName]) { "Unknown potion: $potionName" }
    val t = requireNotNull(ticks) { "Missing ticks for $potionName" }
    val lv = requireNotNull(level) { "Missing level for $potionName" }
    require(t > 0 && lv in 1..MAX_POTION_LEVEL) { "Invalid effect $potionName ($t, $lv)" }
    return PotionEffect(potion.id, t, lv - 1)
}

private object ContactApplier {
    fun applyFirstMatch(
        rules: Array<ContactRule>,
        world: World,
        entity: EntityLivingBase,
        sourceTag: Lazy<NBTTagCompound>,
    ): Boolean {
        for (rule in rules) {
            if (matchesRule(rule, entity, sourceTag) && applyRule(rule, world, entity, sourceTag)) {
                return true
            }
        }
        return false
    }

    private fun matchesRule(
        rule: ContactRule,
        entity: EntityLivingBase,
        sourceTag: Lazy<NBTTagCompound>,
    ): Boolean {
        if (
            entity is EntityHorse && (entity.riddenByEntity != null || entity.ridingEntity != null)
        ) {
            return false
        }
        if (rule.group != null && !rule.group.isInstance(entity)) return false
        return rule.match.all { field ->
            if (field.isBool) {
                sourceTag.value.getBoolean(field.key) == field.boolValue
            } else {
                sourceTag.value.getInteger(field.key) == field.intValue
            }
        }
    }

    private fun applyRule(
        rule: ContactRule,
        world: World,
        entity: EntityLivingBase,
        sourceTag: Lazy<NBTTagCompound>,
    ): Boolean {
        val damage = rule.damage
        return when {
            damage != null -> {
                entity.attackEntityFrom(DamageSource.magic, damage)
                true
            }

            rule.effects.isNotEmpty() -> {
                for (effect in rule.effects) refreshEffect(entity, effect)
                true
            }

            else -> {
                transformEntity(rule.transform, world, entity, sourceTag)
            }
        }
    }

    private fun transformEntity(
        action: TransformAction,
        world: World,
        entity: EntityLivingBase,
        sourceTag: Lazy<NBTTagCompound>,
    ): Boolean {
        val result =
            if (action.targets.isEmpty()) {
                entity
            } else {
                action.targets.firstOrNull(EntityList.stringToClassMapping::containsKey)?.let {
                    EntityList.createEntityByName(it, world) as? EntityLivingBase
                } ?: return false
            }
        if (action.tags.isNotEmpty() || action.copy.isNotEmpty()) {
            val tag =
                if (result === entity) sourceTag.value
                else NBTTagCompound().also(result::writeEntityToNBT)
            applyTags(action, sourceTag, tag)
            result.readEntityFromNBT(tag)
        }
        action.heldItem?.let { result.setCurrentItemOrArmor(0, ItemStack(it)) }
        action.attackDamage?.let {
            result.getEntityAttribute(SharedMonsterAttributes.attackDamage)?.baseValue = it
        }
        if (result !== entity) {
            if (!replaceEntity(world, entity, result)) return false
        }
        grantNearbyTransformAchievement(world, result)
        return true
    }

    private fun grantNearbyTransformAchievement(
        world: World,
        entity: EntityLivingBase,
    ) {
        val area = entity.boundingBox.expand(16.0, 16.0, 16.0)
        for (player in world.getEntitiesWithinAABB(EntityPlayer::class.java, area)) {
            if (player is EntityPlayer) {
                OoenAchievements.grant(player, OoenAchievement.WITCH_WATER_TRANSFORM)
            }
        }
    }

    private fun applyTags(
        action: TransformAction,
        sourceTag: Lazy<NBTTagCompound>,
        target: NBTTagCompound,
    ) {
        for (key in action.copy) {
            sourceTag.value.getTag(key)?.copy()?.let { target.setTag(key, it) }
        }
        for (field in action.tags) {
            if (field.isBool) target.setBoolean(field.key, field.boolValue)
            else target.setInteger(field.key, field.intValue)
        }
    }

    private fun refreshEffect(
        entity: EntityLivingBase,
        effect: PotionEffect,
    ) {
        val potion = Potion.potionTypes[effect.potionID]
        val active = entity.getActivePotionEffect(potion)
        val refresh =
            when {
                active == null -> true
                active.amplifier != effect.amplifier -> active.amplifier < effect.amplifier
                else -> active.duration <= effect.duration - REFRESH_INTERVAL
            }
        if (refresh) entity.addPotionEffect(PotionEffect(effect))
    }

    private fun replaceEntity(
        world: World,
        source: EntityLivingBase,
        result: EntityLivingBase,
    ): Boolean {
        result.setLocationAndAngles(
            source.posX,
            source.boundingBox.minY,
            source.posZ,
            source.rotationYaw,
            source.rotationPitch,
        )
        result.motionX = source.motionX
        result.motionY = source.motionY
        result.motionZ = source.motionZ
        result.health = result.maxHealth * (source.health / source.maxHealth)
        if (source is EntityLiving && result is EntityLiving) {
            if (source.hasCustomNameTag()) result.customNameTag = source.customNameTag
            if (source.isNoDespawnRequired) result.func_110163_bv()
        }
        if (source is EntityAgeable && result is EntityAgeable) {
            result.growingAge = source.growingAge
        }
        if (result is EntityZombie) result.setChild(source.isChild)
        val spawned = world.spawnEntityInWorld(result)
        if (spawned) {
            if (source is EntityHorse && result is EntityHorse) source.dropChestItems()
            source.riddenByEntity?.mountEntity(null)
            source.mountEntity(null)
            source.setDead()
        }
        return spawned
    }
}
