package io.github.izuulo.umcm.core.discovery;

import io.github.izuulo.umcm.core.model.ExportEntry;
import io.github.izuulo.umcm.core.model.InstanceInfo;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

public final class AdapterRegistry
{
	private final List<ConfigAdapter> adapters = new ArrayList<>();

	public AdapterRegistry register(ConfigAdapter adapter)
	{
		this.adapters.removeIf(a -> a.id().equals(adapter.id()));
		this.adapters.add(adapter);
		this.adapters.sort(Comparator.comparingInt(ConfigAdapter::priority));
		return this;
	}

	public List<ConfigAdapter> all()
	{
		return List.copyOf(this.adapters);
	}

	public Optional<ConfigAdapter> get(String id)
	{
		return this.adapters.stream().filter(a -> a.id().equals(id)).findFirst();
	}

	/**
	 * The adapter that will import an entry here: the one that exported it if present and willing, else the
	 * first adapter (by priority) that accepts it, typically the generic file adapter.
	 */
	public Optional<ConfigAdapter> forImport(ExportEntry entry, InstanceInfo instance)
	{
		Optional<ConfigAdapter> named = entry.adapter() == null ? Optional.empty() : this.get(entry.adapter());
		if (named.isPresent() && named.get().canImport(entry, instance)) return named;
		// Fall back to the generic file adapter, then to any adapter that accepts the entry.
		Optional<ConfigAdapter> generic = this.get("generic");
		if (generic.isPresent() && generic.get().canImport(entry, instance)) return generic;
		for (int i = this.adapters.size() - 1; i >= 0; i--)
		{
			ConfigAdapter a = this.adapters.get(i);
			if (a.canImport(entry, instance)) return Optional.of(a);
		}
		return Optional.empty();
	}
}
