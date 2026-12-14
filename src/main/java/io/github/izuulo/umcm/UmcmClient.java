package io.github.izuulo.umcm;

import fi.dy.masa.malilib.event.InitializationHandler;
import net.fabricmc.api.ClientModInitializer;

public class UmcmClient implements ClientModInitializer
{
	@Override
	public void onInitializeClient()
	{
		InitializationHandler.getInstance().registerInitializationHandler(new InitHandler());
	}
}
