import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

public class Inventory {
    private final Map<String, Integer> stock = new HashMap<>();

    public void add(String sku, int qty) {
        if (qty <= 0) throw new IllegalArgumentException("qty must be positive");
        stock.merge(sku, qty, Integer::sum);
    }

    public Optional<Integer> get(String sku) {
        return Optional.ofNullable(stock.get(sku));
    }

    public List<String> lowStock(int threshold) {
        return stock.entrySet().stream()
                .filter(e -> e.getValue() < threshold)
                .map(Map.Entry::getKey)
                .sorted()
                .collect(Collectors.toList());
    }
}
