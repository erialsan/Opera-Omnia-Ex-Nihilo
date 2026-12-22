package ooen

import java.io.File
import java.nio.file.Files
import net.minecraft.entity.player.EntityPlayer
import net.minecraft.init.Blocks
import net.minecraft.init.Items
import net.minecraft.inventory.Container
import net.minecraft.inventory.InventoryCrafting
import net.minecraft.item.ItemStack
import net.minecraft.item.crafting.CraftingManager
import net.minecraft.item.crafting.FurnaceRecipes
import ooen.core.data.DataDirectory
import ooen.core.data.RecipeSystem
import ooen.core.data.RefResolver
import ooen.cribrum.Cribrum
import ooen.cribrum.MeshTier

internal fun checkRecipeSystem() {
    val tempRoot = Files.createTempDirectory("ooen-recipe-regression").toFile()
    val prevRoot = DataDirectory.rootOverride
    try {
        DataDirectory.rootOverride = tempRoot
        DataDirectory.ensureAllDefaults()
        RefResolver.loadAliases()

        // Verify all default recipe files exist on disk after dump.
        for (name in
            listOf(
                "fundamentum.json",
                "cribrum.json",
                "malleus.json",
                "transmutatio.json",
                "industria.json",
                "compressio.json",
                "vita.json",
            )) {
            check(File(tempRoot, "recipes/$name").isFile) { "Missing default recipe file: $name" }
        }

        // Custom recipe file: shaped, shapeless, smelting, id override, disabled, remove_crafting,
        // remove_smelting.
        File(tempRoot, "recipes/z_custom_test.json")
            .writeText(
                """
                [
                  // Test shaped recipe overridden by same id
                  {
                    "id": "test:custom_shaped",
                    "type": "shaped",
                    "output": "minecraft:gold_nugget*2",
                    "pattern": ["AA", "AA"],
                    "keys": { "A": "minecraft:apple" },
                  },
                  {
                    "id": "test:custom_shaped",
                    "type": "shaped",
                    "output": "minecraft:emerald*3",
                    "pattern": ["AA", "AA"],
                    "keys": { "A": "minecraft:apple" },
                  },
                  // Test disabled recipe never registers
                  {
                    "id": "test:disabled_recipe",
                    "type": "shapeless",
                    "output": "minecraft:nether_star",
                    "ingredients": ["minecraft:dirt"],
                  },
                  { "id": "test:disabled_recipe", "disabled": true },
                  // Test smelting recipe
                  {
                    "id": "test:custom_smelt",
                    "type": "smelting",
                    "input": "minecraft:carrot",
                    "output": "minecraft:golden_carrot",
                    "xp": 0.5,
                  },
                ]
                """
                    .trimIndent()
            )

        Cribrum.registerMeshUpgradeRecipeType()
        RecipeSystem.loadAll(clearAfter = true)

        val world = FeatureTestWorld()
        val grid =
            InventoryCrafting(
                object : Container() {
                    override fun canInteractWith(player: EntityPlayer): Boolean = false
                },
                3,
                3,
            )
        for (slot in listOf(0, 1, 3, 4)) grid.setInventorySlotContents(slot, ItemStack(Items.apple))
        val crafted = CraftingManager.getInstance().findMatchingRecipe(grid, world)
        check(crafted?.item === Items.emerald && crafted.stackSize == 3) {
            "Expected 3 emeralds from overridden shaped recipe, got $crafted"
        }

        for (i in 0 until 9) grid.setInventorySlotContents(i, null)
        grid.setInventorySlotContents(0, ItemStack(Blocks.dirt))
        val disabledResult = CraftingManager.getInstance().findMatchingRecipe(grid, world)
        check(disabledResult?.item !== Items.nether_star) { "Disabled recipe should not register" }

        val smelted = FurnaceRecipes.smelting().getSmeltingResult(ItemStack(Items.carrot))
        check(smelted?.item === Items.golden_carrot) { "Custom smelting recipe missing" }

        // Aliases were released after loadAll(clearAfter = true) (zero resident memory).
        check(RefResolver.resolveItem("\$end_crystal") == null) {
            "Transient aliases were not cleared after RecipeSystem.loadAll()"
        }

        // Verify mesh_upgrade custom recipe handler registered via cribrum.json.
        for (i in 0 until 9) grid.setInventorySlotContents(i, null)
        for (slot in listOf(1, 3, 5, 7)) {
            grid.setInventorySlotContents(slot, ItemStack(Items.flint))
        }
        grid.setInventorySlotContents(4, ItemStack(Cribrum.mesh, 1, MeshTier.STRING.metadata))
        val upgraded = CraftingManager.getInstance().findMatchingRecipe(grid, world)
        check(upgraded?.item === Cribrum.mesh && upgraded.itemDamage == MeshTier.FLINT.metadata) {
            "Expected FLINT mesh from mesh_upgrade recipe, got $upgraded"
        }

        // Verify remove_crafting and remove_smelting.
        File(tempRoot, "recipes/z_remove.json")
            .writeText(
                """
                [
                  { "id": "test:rm_craft", "type": "remove_crafting", "output": "minecraft:emerald*3" },
                  { "id": "test:rm_smelt", "type": "remove_smelting", "input": "minecraft:carrot" },
                ]
                """
                    .trimIndent()
            )
        RecipeSystem.loadFile("recipes/z_remove.json")
        for (slot in listOf(0, 1, 3, 4)) grid.setInventorySlotContents(slot, ItemStack(Items.apple))
        check(CraftingManager.getInstance().findMatchingRecipe(grid, world)?.item !== Items.emerald)
        check(FurnaceRecipes.smelting().getSmeltingResult(ItemStack(Items.carrot)) == null)
    } finally {
        DataDirectory.rootOverride = prevRoot
        RefResolver.clearTransientState()
        tempRoot.deleteRecursively()
    }
}
