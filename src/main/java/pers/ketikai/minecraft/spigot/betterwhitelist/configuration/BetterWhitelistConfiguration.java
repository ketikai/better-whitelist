/*
 *    better-whitelist
 *    Copyright (C) 2025  ketikai
 *
 *    This program is free software: you can redistribute it and/or modify
 *    it under the terms of the GNU General Public License as published by
 *    the Free Software Foundation, either version 3 of the License, or
 *    (at your option) any later version.
 *
 *    This program is distributed in the hope that it will be useful,
 *    but WITHOUT ANY WARRANTY; without even the implied warranty of
 *    MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 *    GNU General Public License for more details.
 *
 *    You should have received a copy of the GNU General Public License
 *    along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package pers.ketikai.minecraft.spigot.betterwhitelist.configuration;

import com.fasterxml.jackson.core.JacksonException;
import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.JsonDeserializer;
import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import java.io.IOException;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;
import lombok.Data;
import lombok.NonNull;
import team.idealstate.sugar.next.context.Context;
import team.idealstate.sugar.next.context.annotation.component.Configuration;
import team.idealstate.sugar.next.context.annotation.feature.Scope;
import team.idealstate.sugar.validate.annotation.NotNull;

@Configuration(uri = "config.yml", release = Context.RESOURCE_EMBEDDED + "config.yml")
@Scope(Scope.PROTOTYPE)
@Data
public class BetterWhitelistConfiguration {

    @NonNull
    private final OperatorConfiguration operator;

    @NonNull
    private final CommandConfiguration command;

    @Data
    public static class OperatorConfiguration {

        @NonNull
        @JsonDeserialize(contentAs = String.class)
        private final Set<String> whitelist;

        @NonNull
        @JsonDeserialize(contentAs = String.class)
        private final List<String> rejection;
    }

    @Data
    public static class CommandConfiguration {

        @NonNull
        private final Boolean strict;

        @NonNull
        @JsonDeserialize(contentAs = RulesetConfiguration.class)
        private final List<RulesetConfiguration> rulesets;

        @Data
        public static class RulesetConfiguration {

            @NonNull
            @JsonDeserialize(contentUsing = PatternDeserializer.class)
            private final Set<Pattern> worlds;

            @NonNull
            @JsonDeserialize(contentUsing = PatternDeserializer.class)
            private final Set<Pattern> whitelist;

            @NonNull
            @JsonDeserialize(contentAs = String.class)
            private final List<String> rejection;
        }
    }

    public static final class PatternDeserializer extends JsonDeserializer<Pattern> {
        @Override
        public Pattern deserialize(JsonParser p, DeserializationContext ctxt) throws IOException, JacksonException {
            return Pattern.compile(p.getValueAsString());
        }
    }

    public interface ConfigurationHolder {

        void setConfiguration(@NotNull BetterWhitelistConfiguration configuration);
    }
}
