package com.raptor.regulatory.routing;

import com.raptor.regulatory.adapter.CountryAdapter;
import com.raptor.regulatory.domain.enums.RegulatoryBody;
import com.raptor.regulatory.exception.UnsupportedRegulatoryBodyException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Registry that maps each {@link RegulatoryBody} to its {@link CountryAdapter}.
 *
 * <p>All Spring-managed {@link CountryAdapter} beans are auto-injected and indexed
 * by their {@code supports()} value. This is the Strategy + Registry pattern:
 * adding a new country requires only a new {@link CountryAdapter} bean — no changes
 * to routing logic.</p>
 */
@Slf4j
@Component
public class CountryAdapterRegistry {

    private final Map<RegulatoryBody, CountryAdapter> registry;

    public CountryAdapterRegistry(List<CountryAdapter> adapters) {
        this.registry = adapters.stream()
            .collect(Collectors.toMap(CountryAdapter::supports, Function.identity()));

        log.info("CountryAdapterRegistry initialised with {} adapter(s): {}",
            adapters.size(),
            adapters.stream()
                .map(a -> a.supports().name() + "(" + a.countryCode() + ")")
                .collect(Collectors.joining(", ")));
    }

    /**
     * Returns the adapter for the given regulatory body.
     *
     * @throws UnsupportedRegulatoryBodyException if no adapter is registered
     */
    public CountryAdapter getAdapter(RegulatoryBody body) {
        CountryAdapter adapter = registry.get(body);
        if (adapter == null) {
            throw new UnsupportedRegulatoryBodyException(body);
        }
        return adapter;
    }

    /** Returns the adapter for a string regulatory body name. */
    public CountryAdapter getAdapter(String bodyName) {
        try {
            return getAdapter(RegulatoryBody.valueOf(bodyName.toUpperCase()));
        } catch (IllegalArgumentException ex) {
            throw new UnsupportedRegulatoryBodyException(bodyName);
        }
    }

    public boolean isSupported(RegulatoryBody body) {
        return registry.containsKey(body);
    }

    public boolean isSupported(String bodyName) {
        try {
            return isSupported(RegulatoryBody.valueOf(bodyName.toUpperCase()));
        } catch (IllegalArgumentException ex) {
            return false;
        }
    }
}
