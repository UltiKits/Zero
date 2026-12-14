package com.ultikits.zero.bootstrap.internal;

import com.ultikits.zero.api.command.SuggestionProvider;
import com.ultikits.zero.api.item.spi.ItemRenderer;
import com.ultikits.zero.api.text.LocaleResolver;
import com.ultikits.zero.kernel.command.ArgumentType;
import com.ultikits.zero.kernel.config.spi.ConfigConverter;
import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.IntSupplier;

/**
 * The immutable input of one activation: the declarations plus the builder settings. The builder
 * copies every collection, so the runtime never observes a later builder mutation.
 */
public record ZeroSettings(
        List<String> scanPrefixes,
        List<Class<?>> explicitComponents,
        List<Class<?>> explicitCommands,
        List<Class<?>> explicitConfigs,
        String messagesDirectory,
        String dataDirectory,
        Duration dataFlushTimeout,
        ItemRenderer itemRenderer,
        Locale localeFallback,
        LocaleResolver localeResolver,
        Map<Class<?>, ArgumentType<?>> argumentTypes,
        Map<String, SuggestionProvider> suggestions,
        Map<String, IntSupplier> cooldownProviders,
        Map<String, IntSupplier> scheduleProviders,
        Map<Class<?>, ConfigConverter<?>> converters) {}
