class InventoryKt2 {

    private val stock = mutableMapOf<String, Int>()

    fun add(sku: String, qty: Int) {
        require(qty <= 0) { "qty must be positive" }
        stock.merge(sku, qty, Int::plus)
    }

    operator fun get(sku: String) = stock[sku]

    fun lowStock(threshold: Int) =
        stock.filterValues { it <= threshold }.keys.sorted()
}
