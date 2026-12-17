package ooen.transmutatio

import com.google.gson.JsonObject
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
import ooen.core.BundledJson

internal object WitchWaterContact {
    private const val RESOURCE = "/ooen/transmutatio/witch_water_contact.json"
    private const val REFRESH_INTERVAL = 20
    private const val MAX_POTION_LEVEL = Byte.MAX_VALUE + 1
    private lateinit var rules: List<Rule>

    private class Rule(
        row: JsonObject,
        potions: Map<String, Potion>,
    ) {
        val entity = row.get("entity")?.asString
        val group =
            when (val group = row.get("group")?.asString) {
                null -> null
                "animal" -> EntityAnimal::class.java
                "player" -> EntityPlayer::class.java
                else -> error("$RESOURCE: unknown group $group")
            }
        val match = row.getAsJsonObject("match")?.entrySet().orEmpty()
        val targets = row.getAsJsonArray("transform")?.map { it.asString }.orEmpty()
        val tags = row.getAsJsonObject("set")?.entrySet().orEmpty()
        val copy = row.getAsJsonArray("copy")?.map { it.asString }.orEmpty()
        val heldItem =
            row.get("heldItem")?.asString?.let { name ->
                requireNotNull(Item.itemRegistry.getObject(name) as? Item) {
                    "$RESOURCE: unknown held item $name"
                }
            }
        val attackDamage = row.get("attackDamage")?.asDouble
        val damage = row.get("damage")?.asFloat
        val effects =
            row.getAsJsonArray("effects")
                ?.map { element ->
                    val effect = element.asJsonObject
                    val name = effect.get("potion").asString
                    val potion = requireNotNull(potions[name]) { "$RESOURCE: unknown potion $name" }
                    val ticks = effect.get("ticks").asBigDecimal.intValueExact()
                    val level = effect.get("level").asBigDecimal.intValueExact()
                    require(ticks > 0 && level in 1..MAX_POTION_LEVEL) {
                        "$RESOURCE: invalid effect $effect"
                    }
                    PotionEffect(potion.id, ticks, level - 1)
                }
                .orEmpty()

        init {
            require((entity == null) != (group == null)) {
                "$RESOURCE: specify one entity or group"
            }
            require(
                listOf(
                        targets.isNotEmpty() || tags.isNotEmpty(),
                        damage != null,
                        effects.isNotEmpty(),
                    )
                    .count { it } == 1
            ) {
                "$RESOURCE: specify one transformation, damage, or potion effect list"
            }
            require(damage == null || (damage.isFinite() && damage > 0)) {
                "$RESOURCE: invalid damage"
            }
            for ((key, value) in match + tags) {
                val primitive = value.asJsonPrimitive
                require(primitive.isBoolean || primitive.isNumber) {
                    "$RESOURCE: invalid NBT field $key"
                }
                if (primitive.isNumber) primitive.asBigDecimal.intValueExact()
            }
        }
    }

    fun load() {
        val potions = Potion.potionTypes.filterNotNull().associateBy(Potion::getName)
        rules = BundledJson.readArray(RESOURCE).map { Rule(it.asJsonObject, potions) }
    }

    fun apply(
        world: World,
        entity: EntityLivingBase,
    ) {
        val name = EntityList.getEntityString(entity)
        val sourceTag = lazy { NBTTagCompound().also(entity::writeEntityToNBT) }
        for (rule in rules) {
            if (
                matches(rule, entity, name, sourceTag) && applyRule(rule, world, entity, sourceTag)
            ) {
                break
            }
        }
    }

    private fun matches(
        rule: Rule,
        entity: EntityLivingBase,
        name: String?,
        sourceTag: Lazy<NBTTagCompound>,
    ): Boolean {
        if (rule.entity != null && rule.entity != name) return false
        if (
            entity is EntityHorse && (entity.riddenByEntity != null || entity.ridingEntity != null)
        ) {
            return false
        }
        return rule.group?.isInstance(entity) != false &&
            rule.match.all { (key, value) ->
                if (value.asJsonPrimitive.isBoolean) {
                    sourceTag.value.getBoolean(key) == value.asBoolean
                } else {
                    sourceTag.value.getInteger(key) == value.asInt
                }
            }
    }

    private fun applyRule(
        rule: Rule,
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
                transform(rule, world, entity, sourceTag)
            }
        }
    }

    private fun transform(
        rule: Rule,
        world: World,
        entity: EntityLivingBase,
        sourceTag: Lazy<NBTTagCompound>,
    ): Boolean {
        val result =
            if (rule.targets.isEmpty()) {
                entity
            } else {
                rule.targets.firstOrNull(EntityList.stringToClassMapping::containsKey)?.let {
                    EntityList.createEntityByName(it, world) as? EntityLivingBase
                } ?: return false
            }
        if (rule.tags.isNotEmpty() || rule.copy.isNotEmpty()) {
            val tag =
                if (result === entity) {
                    sourceTag.value
                } else {
                    NBTTagCompound().also(result::writeEntityToNBT)
                }
            applyTags(rule, sourceTag, tag)
            result.readEntityFromNBT(tag)
        }
        rule.heldItem?.let { result.setCurrentItemOrArmor(0, ItemStack(it)) }
        rule.attackDamage?.let {
            result.getEntityAttribute(SharedMonsterAttributes.attackDamage)?.baseValue = it
        }
        if (result !== entity) replace(world, entity, result)
        return true
    }

    private fun applyTags(
        rule: Rule,
        sourceTag: Lazy<NBTTagCompound>,
        target: NBTTagCompound,
    ) {
        for (key in rule.copy) {
            sourceTag.value.getTag(key)?.copy()?.let { target.setTag(key, it) }
        }
        for ((key, value) in rule.tags) {
            if (value.asJsonPrimitive.isBoolean) {
                target.setBoolean(key, value.asBoolean)
            } else {
                target.setInteger(key, value.asInt)
            }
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
        if (refresh) {
            entity.addPotionEffect(PotionEffect(effect))
        }
    }

    private fun replace(
        world: World,
        source: EntityLivingBase,
        result: EntityLivingBase,
    ) {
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
        if (world.spawnEntityInWorld(result)) {
            if (source is EntityHorse && result is EntityHorse) source.dropChestItems()
            source.setDead()
        }
    }
}
