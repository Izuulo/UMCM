package io.github.izuulo.umcm.core.discovery;

import io.github.izuulo.umcm.core.model.InstanceInfo;
import io.github.izuulo.umcm.core.rules.Rules;

import java.io.IOException;
import java.util.Comparator;
import java.util.List;

public final class Discovery
{
	private Discovery() {}

	public static DiscoveryResult run(InstanceInfo instance, List<ConfigAdapter> adapters, Rules rules) throws IOException
	{
		DiscoveryContext ctx = new DiscoveryContext(instance, rules);
		List<ConfigAdapter> ordered = adapters.stream().sorted(Comparator.comparingInt(ConfigAdapter::priority)).toList();
		for (ConfigAdapter adapter : ordered)
		{
			adapter.discover(ctx);
		}
		return ctx.result();
	}
}
