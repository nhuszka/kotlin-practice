//TIP To <b>Run</b> code, press <shortcut actionId="Run"/> or
// click the <icon src="AllIcons.Actions.Execute"/> icon in the gutter.
fun main() {
    val name = "Kotlin"
    //TIP Press <shortcut actionId="ShowIntentionActions"/> with your caret at the highlighted text
    // to see how IntelliJ IDEA suggests fixing it.
    println("Hello, " + name + "!")

    for (i in 1..5) {
        //TIP Press <shortcut actionId="Debug"/> to start debugging your code. We have set one <icon src="AllIcons.Debugger.Db_set_breakpoint"/> breakpoint
        // for you, but you can always add more by pressing <shortcut actionId="ToggleLineBreakpoint"/>.
        println("i = $i")
    }

    val inventory = Inventory()

    inventory.add("sku1", 1)
    inventory.add("sku2", 1)
    inventory.add("sku1", 1)

    println("sku1 inventory: " + inventory.get("sku1").get())
    println("sku2 inventory: " + inventory.get("sku2").get())
    println("low stock: " + inventory.lowStock(2))

    val inventoryKt = InventoryKt()

    inventoryKt.add("sku1", 1)
    inventoryKt.add("sku2", 1)
    inventoryKt.add("sku1", 1)

    println("sku1 inventory: " + inventoryKt.get("sku1"))
    println("sku2 inventory: " + inventoryKt.get("sku2"))
    println("low stock: " + inventoryKt.lowStock(2))

    val inventoryKt2 = InventoryKt2()

    inventoryKt2.add("sku1", 1)
    inventoryKt2.add("sku2", 1)
    inventoryKt2.add("sku1", 1)

    println("sku1 inventory: " + inventoryKt2["sku1"])
    println("sku2 inventory: " + inventoryKt2["sku2"])
    println("low stock: " + inventoryKt.lowStock(2))
}