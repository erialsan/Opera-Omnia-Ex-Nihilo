package ooen.core.data

import net.minecraft.item.Item
import net.minecraft.item.ItemStack
import net.minecraft.nbt.NBTTagCompound
import net.minecraftforge.oredict.OreDictionary

internal const val META_MASK_ALL: Short = -1
private const val UNSIGNED_SHORT_MASK = 0xFFFF

internal fun metaMask(metadata: Int): Short {
    require(metadata in 0..15) { "Invalid block metadata: $metadata" }
    return (1 shl metadata).toShort()
}

internal fun Short.matchesMeta(metadata: Int): Boolean =
    this == META_MASK_ALL || (metadata in 0..15 && (toInt() and (1 shl metadata)) != 0)

internal fun Short.firstMeta(): Int {
    if (this == META_MASK_ALL) return 0
    val bits = toInt() and UNSIGNED_SHORT_MASK
    for (meta in 0..15) {
        if ((bits and (1 shl meta)) != 0) return meta
    }
    return 0
}

// Lightweight item reference that avoids holding full ItemStack wrappers in long-lived registries.
internal class CompactStack(
    val item: Item,
    val meta: Short = 0,
    val count: Byte = 1,
    val nbt: NBTTagCompound? = null,
) {
    val metadata: Int
        get() = meta.toInt() and UNSIGNED_SHORT_MASK

    val stackSize: Int
        get() = count.toInt() and 0xFF

    fun toItemStack(overrideCount: Int = stackSize): ItemStack =
        ItemStack(item, overrideCount, metadata).also { stack ->
            nbt?.let { stack.tagCompound = it.copy() as NBTTagCompound }
        }

    fun matches(other: ItemStack): Boolean {
        if (other.item !== item) return false
        val expectedMeta = metadata
        if (expectedMeta != OreDictionary.WILDCARD_VALUE && other.itemDamage != expectedMeta) {
            return false
        }
        return nbt == null || ItemStack.areItemStackTagsEqual(toItemStack(other.stackSize), other)
    }

    companion object {
        fun from(stack: ItemStack): CompactStack =
            CompactStack(
                item = stack.item,
                meta = stack.itemDamage.toShort(),
                count = stack.stackSize.coerceIn(1, 64).toByte(),
                nbt = stack.tagCompound?.copy() as? NBTTagCompound,
            )
    }
}

// Sorted primitive int array for zero-allocation OreDictionary lookups at runtime.
internal class OreIdSet private constructor(val ids: IntArray) {
    fun isEmpty(): Boolean = ids.isEmpty()

    fun matches(stack: ItemStack): Boolean {
        if (ids.isEmpty()) return false
        val stackIds = OreDictionary.getOreIDs(stack)
        for (id in stackIds) {
            if (ids.binarySearch(id) >= 0) return true
        }
        return false
    }

    companion object {
        val EMPTY = OreIdSet(IntArray(0))

        fun fromNames(names: Iterable<String>): OreIdSet {
            val resolved = names.mapTo(mutableSetOf()) { OreDictionary.getOreID(it) }
            if (resolved.isEmpty()) return EMPTY
            return OreIdSet(resolved.toIntArray().apply { sort() })
        }
    }
}

// Load-time staging container that resolves ID overrides and disabled entries, then is discarded.
internal class StagedRegistry<T : Any> {
    private val entries = linkedMapOf<String, T?>()
    private var anonymousCounter = 0

    fun put(
        id: String?,
        value: T,
    ) {
        val key = id?.takeIf { it.isNotBlank() } ?: "#${anonymousCounter++}"
        entries[key] = value
    }

    fun disable(id: String?) {
        if (!id.isNullOrBlank()) entries[id] = null
    }

    fun activeValues(): List<T> = entries.values.filterNotNull()

    fun activeEntries(): List<Pair<String, T>> =
        entries.entries.mapNotNull { (key, value) -> value?.let { key to it } }
}
