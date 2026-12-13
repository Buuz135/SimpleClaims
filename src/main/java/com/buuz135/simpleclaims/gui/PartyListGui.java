package com.buuz135.simpleclaims.gui;

import com.buuz135.simpleclaims.claim.ClaimManager;
import com.buuz135.simpleclaims.claim.party.PartyInfo;
import com.buuz135.simpleclaims.claim.party.PartyOverride;
import com.buuz135.simpleclaims.claim.party.PartyOverrides;
import com.buuz135.simpleclaims.commands.CommandMessages;
import com.buuz135.simpleclaims.util.TranslationHelper;
import com.hypixel.hytale.codec.Codec;
import com.hypixel.hytale.codec.KeyedCodec;
import com.hypixel.hytale.codec.builder.BuilderCodec;
import com.hypixel.hytale.component.ComponentAccessor;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.math.util.ChunkUtil;
import com.hypixel.hytale.protocol.packets.interface_.CustomPageLifetime;
import com.hypixel.hytale.protocol.packets.interface_.CustomUIEventBindingType;
import com.hypixel.hytale.server.core.Message;
import com.hypixel.hytale.server.core.entity.entities.Player;
import com.hypixel.hytale.server.core.entity.entities.player.pages.InteractiveCustomUIPage;
import com.hypixel.hytale.server.core.modules.entity.component.TransformComponent;
import com.hypixel.hytale.server.core.ui.builder.EventData;
import com.hypixel.hytale.server.core.ui.builder.UICommandBuilder;
import com.hypixel.hytale.server.core.ui.builder.UIEventBuilder;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import dev.unnm3d.codeclib.config.CodecFactory;
import dev.unnm3d.codeclib.config.FieldName;
import org.checkerframework.checker.nullness.compatqual.NonNullDecl;

import javax.annotation.Nonnull;

public class PartyListGui extends InteractiveCustomUIPage<PartyListGui.PartyListCodec> {

    private String searchQuery;
    private String requestingConfirmation;

    public PartyListGui(@NonNullDecl PlayerRef playerRef) {
        super(playerRef, CustomPageLifetime.CanDismiss, CodecFactory.createClassCodec(PartyListCodec.class));
        this.searchQuery = "";
        this.requestingConfirmation = "-1";
    }

    @Override
    public void handleDataEvent(@NonNullDecl Ref<EntityStore> ref, @NonNullDecl Store<EntityStore> store, @NonNullDecl PartyListCodec data) {
        super.handleDataEvent(ref, store, data);
        var permission = CommandMessages.ADMIN_PERM + "admin-party-list";
        if (!playerRef.hasPermission(permission)) {
            this.close();
            return;
        }
        if (data.searchQuery != null) {
            this.searchQuery = data.searchQuery;
            UICommandBuilder commandBuilder = new UICommandBuilder();
            UIEventBuilder eventBuilder = new UIEventBuilder();
            buildList(ref, commandBuilder, eventBuilder, store);
            this.sendUpdate(commandBuilder, eventBuilder, false);
            return;
        }
        if (data.action != null) {
            var split = data.action.split(":", 2);
            if (split.length != 2) return;
            var party = ClaimManager.getInstance().getParties().get(split[1]);
            if (party == null) return;
            if (split[0].equals("Edit")) {
                var player = store.getComponent(ref, Player.getComponentType());
                player.getPageManager().openCustomPage(ref, store, new PartyInfoEditGui(playerRef, party, true, permission));
                return;
            }
            var claim = split[0].equals("Claim");
            if (claim && !playerRef.hasPermission(CommandMessages.ADMIN_PERM + "admin-chunk")) return;
            if (claim || split[0].equals("Use")) {
                ClaimManager.getInstance().getAdminUsageParty().put(playerRef.getUuid(), party.getId());
                playerRef.sendMessage(Message.join(CommandMessages.NOW_USING_PARTY, Message.raw(party.getName())));
                if (claim) {
                    var player = store.getComponent(ref, Player.getComponentType());
                    var position = store.getComponent(ref, TransformComponent.getComponentType());
                    player.getPageManager().openCustomPage(ref, store, new ChunkInfoGui(playerRef, player.getWorld().getName(), ChunkUtil.chunkCoordinate(position.getPosition().x()), ChunkUtil.chunkCoordinate(position.getPosition().z()), true));
                }
                return;
            }
        }
        if (data.removeButtonAction != null) {
            var split = data.removeButtonAction.split(":", 2);
            if (split.length != 2) return;
            var action = split[0];
            var index = split[1];
            if (action.equals("Click")) {
                this.requestingConfirmation = index;
            }
            if (action.equals("Delete")) {
                var party = ClaimManager.getInstance().getParties().get(index);
                if (party != null) {
                    ClaimManager.getInstance().disbandParty(party);
                    playerRef.sendMessage(CommandMessages.PARTY_DISBANDED);
                }
            }
            UICommandBuilder commandBuilder = new UICommandBuilder();
            UIEventBuilder eventBuilder = new UIEventBuilder();
            this.build(ref, commandBuilder, eventBuilder, store);
            this.sendUpdate(commandBuilder, eventBuilder, true);
            return;
        }
        this.sendUpdate();
    }

    @Override
    public void build(@NonNullDecl Ref<EntityStore> ref, @NonNullDecl UICommandBuilder uiCommandBuilder, @NonNullDecl UIEventBuilder uiEventBuilder, @NonNullDecl Store<EntityStore> store) {
        uiCommandBuilder.append("Pages/Buuz135_SimpleClaims_OpPartyList.ui");
        uiCommandBuilder.set("#SearchInput.Value", searchQuery);
        uiEventBuilder.addEventBinding(CustomUIEventBindingType.ValueChanged, "#SearchInput", EventData.of("@SearchQuery", "#SearchInput.Value"), false);
        buildList(ref, uiCommandBuilder, uiEventBuilder, store);
    }

    private void buildList(@Nonnull Ref<EntityStore> ref, @Nonnull UICommandBuilder uiCommandBuilder, @Nonnull UIEventBuilder uiEventBuilder, @Nonnull ComponentAccessor<EntityStore> store) {
        uiCommandBuilder.clear("#PartyCards");
        uiCommandBuilder.appendInline("#Main #PartyList", "Group #PartyCards { LayoutMode: Left; }");
        var i = 0;
        for (PartyInfo value : ClaimManager.getInstance().getParties().values()) {
            if (!value.getName().toLowerCase().contains(searchQuery.toLowerCase())) continue;
            uiCommandBuilder.append("#PartyCards", "Pages/Buuz135_SimpleClaims_OpPartyListEntry.ui");
            uiCommandBuilder.set("#PartyCards[" + i + "] #PartyName.Text", value.getName());
            uiEventBuilder.addEventBinding(CustomUIEventBindingType.Activating, "#PartyCards[" + i + "] #EditPartyButton", EventData.of("Action", "Edit:" + value.getId().toString()), false);
            uiEventBuilder.addEventBinding(CustomUIEventBindingType.Activating, "#PartyCards[" + i + "] #ClaimButton", EventData.of("Action", "Claim:" + value.getId().toString()), false);
            uiEventBuilder.addEventBinding(CustomUIEventBindingType.Activating, "#PartyCards[" + i + "] #UsePartyButton", EventData.of("Action", "Use:" + value.getId().toString()), false);
            if (this.requestingConfirmation.equals(value.getId().toString())) {
                uiCommandBuilder.set("#PartyCards[" + i + "] #RemovePartyButton.Text", TranslationHelper.rawTextOrEnglish("ui.simpleclaims.common.areYouSure", this.playerRef));
                uiEventBuilder.addEventBinding(CustomUIEventBindingType.Activating, "#PartyCards[" + i + "] #RemovePartyButton", EventData.of("RemoveButtonAction", "Delete:" + value.getId().toString()), false);
                uiEventBuilder.addEventBinding(CustomUIEventBindingType.MouseExited, "#PartyCards[" + i + "] #RemovePartyButton", EventData.of("RemoveButtonAction", "Click:-1"), false);
            } else {
                uiEventBuilder.addEventBinding(CustomUIEventBindingType.Activating, "#PartyCards[" + i + "] #RemovePartyButton", EventData.of("RemoveButtonAction", "Click:" + value.getId().toString()), false);
            }
            ++i;
        }
    }

    public static class PartyListCodec {
        @FieldName("Action")
        private String action;
        @FieldName("@SearchQuery")
        private String searchQuery;
        @FieldName("RemoveButtonAction")
        private String removeButtonAction;

    }
}
