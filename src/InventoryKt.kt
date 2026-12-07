class InventoryKt {

    private val stock : HashMap<String, Int> = HashMap()

    fun add(sku: String, qty: Int) {
        if (qty <= 0) throw IllegalArgumentException("qty must be positive")
        var value : Int = stock.getOrDefault(sku, 0)
        value += qty
        stock[sku] = value
    }

    fun get(sku: String) : Int? {
        return stock.getOrDefault(sku, null)
    }

    fun lowStock(threshold: Int) : List<String> {
        return stock.entries.stream()
            .filter { it.value < threshold }
            .map { it.key }
            .sorted()
            .toList()
    }
}

