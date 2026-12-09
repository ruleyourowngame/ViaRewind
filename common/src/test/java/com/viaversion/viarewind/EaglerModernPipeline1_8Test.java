/*
 * This file is part of ViaRewind - https://github.com/ViaVersion/ViaRewind
 * Copyright (C) 2018-2026 ViaVersion and contributors
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <http://www.gnu.org/licenses/>.
 */
package com.viaversion.viarewind;

import com.viaversion.nbt.tag.CompoundTag;
import com.viaversion.nbt.tag.ListTag;
import com.viaversion.nbt.tag.StringTag;
import com.viaversion.nbt.tag.Tag;
import com.viaversion.viabackwards.api.ViaBackwardsPlatform;
import com.viaversion.viarewind.api.ViaRewindPlatform;
import com.viaversion.viaversion.ViaManagerImpl;
import com.viaversion.viaversion.api.Via;
import com.viaversion.viaversion.api.eagler.EaglerModern;
import com.viaversion.viaversion.api.platform.ViaPlatformLoader;
import com.viaversion.viaversion.api.protocol.packet.State;
import com.viaversion.viaversion.api.protocol.version.ProtocolVersion;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.commands.ViaCommandHandler;
import com.viaversion.viaversion.configuration.AbstractViaConfig;
import com.viaversion.viaversion.connection.UserConnectionImpl;
import com.viaversion.viaversion.libs.gson.JsonParser;
import com.viaversion.viaversion.platform.NoopInjector;
import com.viaversion.viaversion.platform.UserConnectionViaVersionPlatform;
import com.viaversion.viaversion.protocol.ProtocolPipelineImpl;
import com.viaversion.viaversion.protocols.v1_8to1_9.packet.ClientboundPackets1_8;
import com.viaversion.viaversion.protocols.v26_2to26_3.packet.ClientboundPackets26_3;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.channel.ChannelInboundHandlerAdapter;
import io.netty.channel.ChannelOutboundHandlerAdapter;
import io.netty.channel.embedded.EmbeddedChannel;
import io.netty.handler.codec.EncoderException;
import java.io.File;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.logging.Logger;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A 26.3 server's text through ViaVersion, ViaBackwards and ViaRewind to an Eaglercraft 1.8 client, with and without
 * the EaglerModern features.
 */
final class EaglerModernPipeline1_8Test {

    private static final int TEXT = EaglerModern.HEX_JSON | EaglerModern.LEGACY_HEX | EaglerModern.SHADOW_COLOR | EaglerModern.LONG_TEAM_TEXT;

    @BeforeAll
    static void bootstrap(@TempDir final File dataFolder) throws InterruptedException {
        ViaManagerImpl.initAndLoad(new UserConnectionViaVersionPlatform(null) {
            @Override
            public String getPlatformName() {
                return "Test";
            }

            @Override
            public String getPlatformVersion() {
                return "test";
            }

            @Override
            public Logger createLogger(final String name) {
                return Logger.getGlobal();
            }

            @Override
            protected AbstractViaConfig createConfig() {
                return new AbstractViaConfig(null, null) {
                    @Override
                    public void reload() {
                    }
                };
            }
        }, new NoopInjector(), new ViaCommandHandler(false), ViaPlatformLoader.NOOP);
        new ViaBackwardsPlatform() {
            @Override
            public Logger getLogger() {
                return Logger.getGlobal();
            }

            @Override
            public void disable() {
                throw new IllegalStateException("ViaBackwards was disabled");
            }

            @Override
            public boolean isOutdated() {
                return false;
            }

            @Override
            public File getDataFolder() {
                return dataFolder;
            }
        }.init(new File(dataFolder, "config-vb.yml"));
        new ViaRewindPlatform() {
            @Override
            public Logger getLogger() {
                return Logger.getGlobal();
            }

            @Override
            public File getDataFolder() {
                return dataFolder;
            }
        }.init(new File(dataFolder, "config-vr.yml"));
        while (!Via.getManager().getProtocolManager().checkForMappingCompletion(true)) {
            Thread.sleep(100);
        }
    }

    private static UserConnectionImpl user(final int features) {
        final EmbeddedChannel channel = new EmbeddedChannel(new ChannelInboundHandlerAdapter());
        channel.pipeline().addLast(Via.getManager().getInjector().getEncoderName(), new ChannelOutboundHandlerAdapter());
        final UserConnectionImpl user = new UserConnectionImpl(channel, true);
        final UUID uuid = UUID.randomUUID();
        user.getProtocolInfo().setUuid(uuid);
        user.getProtocolInfo().setProtocolVersion(ProtocolVersion.v1_8);
        user.getProtocolInfo().setServerProtocolVersion(ProtocolVersion.v26_3);
        user.getProtocolInfo().setClientState(State.PLAY);
        user.getProtocolInfo().setServerState(State.PLAY);
        final ProtocolPipelineImpl pipeline = new ProtocolPipelineImpl(user);
        Via.getManager().getProtocolManager().getProtocolPath(ProtocolVersion.v1_8, ProtocolVersion.v26_3).forEach(entry -> pipeline.add(entry.protocol()));
        if (features != 0) {
            EaglerModern.set(uuid, 1, features);
        }
        return user;
    }

    private static ByteBuf send(final UserConnectionImpl user, final ClientboundPackets26_3 type, final Consumer<ByteBuf> body) throws Exception {
        final ByteBuf buf = Unpooled.buffer();
        Types.VAR_INT.writePrimitive(buf, type.getId());
        body.accept(buf);
        user.transformClientbound(buf, EncoderException::new);
        return buf;
    }

    static Tag gradient() {
        final CompoundTag root = new CompoundTag();
        root.putString("text", "");
        final ListTag<CompoundTag> extra = new ListTag<>(CompoundTag.class);
        final String[] colors = {"#ff5555", "#ff8844", "#ffbb33"};
        for (int i = 0; i < 3; i++) {
            final CompoundTag letter = new CompoundTag();
            letter.putString("text", String.valueOf("Arc".charAt(i)));
            letter.putString("color", colors[i]);
            extra.add(letter);
        }
        root.put("extra", extra);
        root.putInt("shadow_color", 0x80112233);
        return root;
    }

    private static String chat(final int features) throws Exception {
        final ByteBuf out = send(user(features), ClientboundPackets26_3.SYSTEM_CHAT, buf -> {
            Types.TAG.write(buf, gradient());
            buf.writeBoolean(false);
        });
        assertEquals(ClientboundPackets1_8.CHAT.getId(), Types.VAR_INT.readPrimitive(out));
        return JsonParser.parseString(Types.STRING.read(out)).toString();
    }

    @Test
    void chatKeepsHexAndShadowForCapableClients() throws Exception {
        final String json = chat(TEXT);
        assertTrue(json.contains("\"color\":\"#ff5555\""), json);
        assertTrue(json.contains("\"color\":\"#ff8844\""), json);
        assertTrue(json.contains("\"color\":\"#ffbb33\""), json);
        assertTrue(json.contains("\"shadow_color\":" + 0x80112233), json);
        assertFalse(json.contains("viaversion:eagler_hex"), json);

        final String stock = chat(0);
        assertFalse(stock.contains("#"), stock);
        assertFalse(stock.contains("shadow_color"), stock);
    }

    private static String title(final int features) throws Exception {
        final ByteBuf out = send(user(features), ClientboundPackets26_3.SET_TITLE_TEXT, buf -> Types.TAG.write(buf, gradient()));
        assertEquals(ClientboundPackets1_8.SET_TITLES.getId(), Types.VAR_INT.readPrimitive(out));
        assertEquals(0, Types.VAR_INT.readPrimitive(out)); // Set title
        return JsonParser.parseString(Types.STRING.read(out)).toString();
    }

    @Test
    void titleKeepsHexForCapableClients() throws Exception {
        final String json = title(TEXT);
        assertTrue(json.contains("\"color\":\"#ff8844\""), json);
        assertFalse(title(0).contains("#"));
    }

    private static String[] team(final int features) throws Exception {
        final ByteBuf out = send(user(features), ClientboundPackets26_3.SET_PLAYER_TEAM, buf -> {
            Types.STRING.write(buf, "vip");
            buf.writeByte(0);
            Types.TAG.write(buf, new StringTag("VIP team"));
            final CompoundTag prefix = new CompoundTag();
            prefix.putString("text", "[Champion of Arch] ");
            prefix.putString("color", "#ffaa01");
            Types.TAG.write(buf, prefix);
            Types.TAG.write(buf, new StringTag(""));
            Types.VAR_INT.writePrimitive(buf, 0);
            Types.VAR_INT.writePrimitive(buf, 0);
            Types.BOOL_OPTIONAL_VAR_INT.write(buf, null);
            buf.writeByte(0);
            Types.STRING_ARRAY.write(buf, new String[]{"Player"});
        });
        assertEquals(ClientboundPackets1_8.SET_PLAYER_TEAM.getId(), Types.VAR_INT.readPrimitive(out));
        Types.STRING.read(out);
        out.readByte();
        return new String[]{Types.STRING.read(out), Types.STRING.read(out), Types.STRING.read(out)};
    }

    @Test
    void teamPrefix() throws Exception {
        final String[] modern = team(TEXT);
        final String[] stock = team(0);
        System.out.println("1.8 team prefix, capable: " + modern[1] + " | stock: " + stock[1]);
        assertTrue(stock[1].length() <= 16, stock[1]);
        assertFalse(stock[1].contains("§x"), stock[1]);
        // With the ViaBackwards fork: §x and the whole prefix; with stock ViaBackwards: the stock prefix
        assertTrue(modern[1].equals(stock[1]) || modern[1].startsWith("§x§f§f§a§a§0§1[Champion of Arch] "), modern[1]);
    }

    @Test
    void tabListHeaderKeepsHex() throws Exception {
        final ByteBuf out = send(user(TEXT), ClientboundPackets26_3.TAB_LIST, buf -> {
            Types.TAG.write(buf, gradient());
            Types.TAG.write(buf, gradient());
        });
        assertEquals(ClientboundPackets1_8.TAB_LIST.getId(), Types.VAR_INT.readPrimitive(out));
        final String header = Types.STRING.read(out);
        assertTrue(header.contains("#ff8844"), header);
    }

    private static String actionBar(final int features) throws Exception {
        final ByteBuf out = send(user(features), ClientboundPackets26_3.SET_ACTION_BAR_TEXT, buf -> Types.TAG.write(buf, gradient()));
        assertEquals(ClientboundPackets1_8.CHAT.getId(), Types.VAR_INT.readPrimitive(out));
        final String json = Types.STRING.read(out);
        assertEquals(2, out.readByte()); // Action bar
        return JsonParser.parseString(json).getAsJsonObject().get("text").getAsString();
    }

    @Test
    void actionBarBecomesLegacyHex() throws Exception {
        // 1.10 and older show the action bar as legacy text (ViaBackwards 1.11 -> 1.10)
        final String modern = actionBar(TEXT);
        assertTrue(modern.contains("§x§f§f§5§5§5§5") && modern.contains("§y§8§0§1§1§2§2§3§3"), modern);
        final String stock = actionBar(0);
        assertFalse(stock.contains("§x") || stock.contains("§y"), stock);
    }

    @Test
    void disconnectKeepsHex() throws Exception {
        final ByteBuf out = send(user(TEXT), ClientboundPackets26_3.DISCONNECT, buf -> Types.TAG.write(buf, gradient()));
        assertEquals(ClientboundPackets1_8.DISCONNECT.getId(), Types.VAR_INT.readPrimitive(out));
        final String reason = Types.STRING.read(out);
        assertTrue(reason.contains("#ffbb33"), reason);
    }
}
