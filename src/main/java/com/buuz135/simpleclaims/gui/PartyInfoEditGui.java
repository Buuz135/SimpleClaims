package com.buuz135.simpleclaims.gui;

import com.buuz135.simpleclaims.claim.ClaimManager;
import com.buuz135.simpleclaims.claim.party.PartyInfo;
import com.buuz135.simpleclaims.claim.party.PartyInvite;
import com.buuz135.simpleclaims.claim.party.PartyOverride;
import com.buuz135.simpleclaims.claim.party.PartyOverrides;
import com.buuz135.simpleclaims.Main;
import com.buuz135.simpleclaims.commands.CommandMessages;
import com.buuz135.simpleclaims.gui.subscreens.ChunkListGui;
import com.buuz135.simpleclaims.gui.subscreens.InteractGui;
import com.buuz135.simpleclaims.gui.subscreens.PermissionEditGui;
import com.buuz135.simpleclaims.util.TranslationHelper;
import com.hypixel.hytale.codec.Codec;
import com.hypixel.hytale.codec.KeyedCodec;
import com.hypixel.hytale.codec.builder.BuilderCodec;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.protocol.packets.interface_.CustomPageLifetime;
import com.hypixel.hytale.protocol.packets.interface_.CustomUIEventBindingType;
import com.hypixel.hytale.server.core.Message;
import com.hypixel.hytale.server.core.entity.entities.Player;
import com.hypixel.hytale.server.core.entity.entities.player.pages.InteractiveCustomUIPage;
import com.hypixel.hytale.server.core.ui.DropdownEntryInfo;
import com.hypixel.hytale.server.core.ui.LocalizableString;
import com.hypixel.hytale.server.core.ui.builder.EventData;
import com.hypixel.hytale.server.core.ui.builder.UICommandBuilder;
import com.hypixel.hytale.server.core.ui.builder.UIEventBuilder;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.Universe;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import org.checkerframework.checker.nullness.compatqual.NonNullDecl;

import java.util.ArrayList;
import java.util.UUID;

public class PartyInfoEditGui extends InteractiveCustomUIPage<PartyInfoEditGui.PartyInfoData> {

    private final PartyInfo info;
    private String name;
    private String description;
    private int requestingConfirmation;
    private final boolean isOpEdit;
    private final String permission;
    private UUID inviteDropdown;
    private UUID alliesDropdown;

    public PartyInfoEditGui(@NonNullDecl PlayerRef playerRef, PartyInfo info, boolean isOpEdit, String permission) {
        super(playerRef, CustomPageLifetime.CanDismiss, PartyInfoData.CODEC);
        this.info = info;
        this.name = info.getName();
        this.description = info.getDescription();
        this.requestingConfirmation = -1;
        this.isOpEdit = isOpEdit;
        this.permission = permission;
    }

    public boolean canModify() {
        if (!playerRef.hasPermission(permission)) return false;
        if (isOpEdit) return ClaimManager.getInstance().getPartyById(info.getId()) == info;
        return ClaimManager.getInstance().getPartyFromPlayer(playerRef.getUuid()) == info
                && info.hasPermission(playerRef.getUuid(), PartyOverrides.PARTY_PROTECTION_MODIFY_INFO);
    }

    public boolean isPermissionTarget(UUID uuid) {
        return uuid != null && !info.isOwner(uuid) && (info.isMember(uuid)
                || info.getPlayerAllies().contains(uuid) || info.getPartyAllies().contains(uuid));
    }

    private static UUID parseUuid(String value) {
        try {
            return UUID.fromString(value);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    @Override
    public void handleDataEvent(@NonNullDecl Ref<EntityStore> ref, @NonNullDecl Store<EntityStore> store, @NonNullDecl PartyInfoData data) {
        super.handleDataEvent(ref, store, data);
        var player = store.getComponent(ref, Player.getComponentType());
        if (!canModify()) {
            this.sendUpdate();
            return;
        }
        if (data.name != null) {
            this.name = data.name;
        }
        if (data.description != null) {
            this.description = data.description;
        }
        if (data.save != null) {
            this.info.setName(this.name);
            this.description = this.description.replace("\n", "");
            this.info.setDescription(this.description);
            ClaimManager.getInstance().queueMapUpdateForParty(this.info);
            ClaimManager.getInstance().saveParty(this.info);
        }
        if (data.cancel != null) {
            this.close();
        }
        if (data.removeButtonAction != null) {
            var split = data.removeButtonAction.split(":", 2);
            if (split.length != 2) return;
            var action = split[0];
            if (action.equals("DeleteInvite")) {
                if (!isOpEdit && !info.hasPermission(playerRef.getUuid(), PartyOverrides.PARTY_PROTECTION_INVITE_PLAYERS)) return;
                var recipient = parseUuid(split[1]);
                if (recipient == null) return;
                var invites = ClaimManager.getInstance().getPartyInvites();
                var invite = invites.get(recipient);
                if (invite == null || !invite.party().equals(info.getId())) return;
                invites.remove(recipient, invite);
                UICommandBuilder commandBuilder = new UICommandBuilder();
                UIEventBuilder eventBuilder = new UIEventBuilder();
                this.build(ref, commandBuilder, eventBuilder, store);
                this.sendUpdate(commandBuilder, eventBuilder, true);
                return;
            }
            if (action.equals("DeleteAllyPlayer")) {
                if (!isOpEdit && !info.hasPermission(playerRef.getUuid(), PartyOverrides.PARTY_PROTECTION_ADD_ALLIES)) return;
                if (!this.info.getPlayerAllies().remove(parseUuid(split[1]))) return;
                ClaimManager.getInstance().saveParty(this.info);
                UICommandBuilder commandBuilder = new UICommandBuilder();
                UIEventBuilder eventBuilder = new UIEventBuilder();
                this.build(ref, commandBuilder, eventBuilder, store);
                this.sendUpdate(commandBuilder, eventBuilder, true);
                return;
            }
            if (action.equals("DeleteAllyParty")) {
                if (!isOpEdit && !info.hasPermission(playerRef.getUuid(), PartyOverrides.PARTY_PROTECTION_ADD_ALLIES)) return;
                if (!this.info.getPartyAllies().remove(parseUuid(split[1]))) return;
                ClaimManager.getInstance().saveParty(this.info);
                UICommandBuilder commandBuilder = new UICommandBuilder();
                UIEventBuilder eventBuilder = new UIEventBuilder();
                this.build(ref, commandBuilder, eventBuilder, store);
                this.sendUpdate(commandBuilder, eventBuilder, true);
                return;
            }
            if (action.equals("Click")){
                try {
                    this.requestingConfirmation = Integer.parseInt(split[1]);
                } catch (NumberFormatException e) {
                    return;
                }
            }
            if (action.equals("Delete")){
                var member = parseUuid(split[1]);
                if (member == null || this.info.isOwner(member) || !this.info.isMember(member)) return;
                this.info.removeMember(member);
                ClaimManager.getInstance().saveParty(this.info);
            }
            if (action.equals("PlaceBlocksSetting") && (isOpEdit || Main.CONFIG.get().isAllowPartyPlaceBlockSetting())) {
                this.info.setOverride(new PartyOverride(PartyOverrides.PARTY_PROTECTION_PLACE_BLOCKS, new PartyOverride.PartyOverrideValue("bool", !this.info.isBlockPlaceEnabled())));
                ClaimManager.getInstance().saveParty(this.info);
            }
            if (action.equals("BreakBlocksSetting") && (isOpEdit || Main.CONFIG.get().isAllowPartyBreakBlockSetting())) {
                this.info.setOverride(new PartyOverride(PartyOverrides.PARTY_PROTECTION_BREAK_BLOCKS, new PartyOverride.PartyOverrideValue("bool", !this.info.isBlockBreakEnabled())));
                ClaimManager.getInstance().saveParty(this.info);
            }
            if (action.equals("InteractBlocksSetting") && (isOpEdit || Main.CONFIG.get().isAllowPartyInteractBlockSetting())) {
                this.info.setOverride(new PartyOverride(PartyOverrides.PARTY_PROTECTION_INTERACT, new PartyOverride.PartyOverrideValue("bool", !this.info.isBlockInteractEnabled())));
                ClaimManager.getInstance().saveParty(this.info);
            }
            if (action.equals("PVPSetting") && (isOpEdit || Main.CONFIG.get().isAllowPartyPVPSetting())) {
                this.info.setOverride(new PartyOverride(PartyOverrides.PARTY_PROTECTION_PVP, new PartyOverride.PartyOverrideValue("bool", !this.info.isPVPEnabled())));
                ClaimManager.getInstance().saveParty(this.info);
            }
            if (action.equals("AllowEntrySetting") && Main.CONFIG.get().isEnableAlloyEntryTesting() && (isOpEdit || Main.CONFIG.get().isAllowPartyAllowEntrySetting())) {
                this.info.setOverride(new PartyOverride(PartyOverrides.PARTY_PROTECTION_ALLOW_ENTRY, new PartyOverride.PartyOverrideValue("bool", !this.info.isAllowEntryEnabled())));
                ClaimManager.getInstance().saveParty(this.info);
            }
            if (action.equals("FriendlyFireSetting") && (isOpEdit || Main.CONFIG.get().isAllowPartyFriendlyFireSetting())) {
                this.info.setOverride(new PartyOverride(PartyOverrides.PARTY_PROTECTION_FRIENDLY_FIRE, new PartyOverride.PartyOverrideValue("bool", !this.info.isFriendlyFireEnabled())));
                ClaimManager.getInstance().saveParty(this.info);
            }
            UICommandBuilder commandBuilder = new UICommandBuilder();
            UIEventBuilder eventBuilder = new UIEventBuilder();
            this.build(ref, commandBuilder, eventBuilder, store);
            this.sendUpdate(commandBuilder, eventBuilder, true);
            return;
        }
        if (data.claimColor != null) {
            try {
                this.info.setColor(0xFF000000 | Integer.parseInt(data.claimColor.substring(1,7), 16));
            } catch (NumberFormatException e) {
                System.out.println("Invalid color");
            }
        }
        if (data.inviteDropdown != null) {
            this.inviteDropdown = parseUuid(data.inviteDropdown);
        }
        if (data.alliesDropdown != null) {
            this.alliesDropdown = parseUuid(data.alliesDropdown);
        }
        if (data.button != null) {
            if (data.button.equals("Invite") && this.inviteDropdown != null) {
                if (playerRef.hasPermission(CommandMessages.BASE_PERM + "create-invite") && (isOpEdit || info.hasPermission(playerRef.getUuid(), PartyOverrides.PARTY_PROTECTION_INVITE_PLAYERS))) {
                    if (Main.CONFIG.get().getMaxPartyMembers() != -1 && (this.info.getMembers().length + ClaimManager.getInstance().getPartyInvites().values().stream().filter(partyInvite -> partyInvite.party().equals(this.info.getId())).count()) >= Main.CONFIG.get().getMaxPartyMembers()) {
                        playerRef.sendMessage(CommandMessages.PARTY_MEMBER_LIMIT_REACHED);
                        return;
                    }
                    if (!this.info.isOwnerOrMember(this.inviteDropdown) && ClaimManager.getInstance().getPartyFromPlayer(this.inviteDropdown) == null) {
                        var invited = Universe.get().getPlayer(this.inviteDropdown);
                        if (invited != null) {
                            ClaimManager.getInstance().invitePlayerToParty(invited, this.info, this.playerRef);
                            invited.sendMessage(CommandMessages.PARTY_INVITE_RECEIVED.param("party_name", this.info.getName()).param("username", this.playerRef.getUsername()));
                            UICommandBuilder commandBuilder = new UICommandBuilder();
                            UIEventBuilder eventBuilder = new UIEventBuilder();
                            this.build(ref, commandBuilder, eventBuilder, store);
                            this.sendUpdate(commandBuilder, eventBuilder, true);
                            return;
                        }
                    }
                } else {
                    playerRef.sendMessage(Message.translation("commands.parsing.error.noPermissionForCommand"));
                }
            }
            if (data.button.equals("Allies") && this.alliesDropdown != null) {
                if (!isOpEdit && !info.hasPermission(playerRef.getUuid(), PartyOverrides.PARTY_PROTECTION_ADD_ALLIES)) return;
                if (Main.CONFIG.get().getMaxPartyAllies() != -1 && (this.info.getPartyAllies().size() + this.info.getPlayerAllies().size()) >= Main.CONFIG.get().getMaxPartyAllies()) {
                    playerRef.sendMessage(CommandMessages.PARTY_ALLY_LIMIT_REACHED);
                    return;
                }
                var invited = Universe.get().getPlayer(this.alliesDropdown);
                if (invited != null) { //IS Player
                    this.info.getPlayerAllies().add(invited.getUuid());
                    ClaimManager.getInstance().saveParty(this.info);
                    UICommandBuilder commandBuilder = new UICommandBuilder();
                    UIEventBuilder eventBuilder = new UIEventBuilder();
                    this.build(ref, commandBuilder, eventBuilder, store);
                    this.sendUpdate(commandBuilder, eventBuilder, true);
                    return;
                } else {
                    var party = ClaimManager.getInstance().getPartyById(this.alliesDropdown);
                    if (party != null) {
                        this.info.getPartyAllies().add(party.getId());
                        ClaimManager.getInstance().saveParty(this.info);
                        UICommandBuilder commandBuilder = new UICommandBuilder();
                        UIEventBuilder eventBuilder = new UIEventBuilder();
                        this.build(ref, commandBuilder, eventBuilder, store);
                        this.sendUpdate(commandBuilder, eventBuilder, true);
                        return;
                    }
                }
            }
            if (data.button != null && data.button.startsWith("EditMemberPerms:")) {
                UUID uuid = parseUuid(data.button.substring("EditMemberPerms:".length()));
                if (!isPermissionTarget(uuid)) return;
                player.getPageManager().openCustomPage(ref, store, new PermissionEditGui(playerRef, this.info, uuid, this, this.isOpEdit));
                return;
            }
            if (data.button.equals("SeeClaimedChunks")) {
                if (!isOpEdit && !info.hasPermission(playerRef.getUuid(), PartyOverrides.PARTY_PROTECTION_CLAIM_UNCLAIM)) return;
                player.getPageManager().openCustomPage(ref, store, new ChunkListGui(playerRef, this.info, this, this.isOpEdit));
                return;
            }
            if (data.button.equals("EditInteract")) {
                if (!isOpEdit && !Main.CONFIG.get().isAllowPartyInteractBlockSetting()) return;
                player.getPageManager().openCustomPage(ref, store, new InteractGui(playerRef, this.info, this, this.isOpEdit));
                return;
            }
        }
        this.sendUpdate();
    }

    @Override
    public void build(@NonNullDecl Ref<EntityStore> ref, @NonNullDecl UICommandBuilder uiCommandBuilder, @NonNullDecl UIEventBuilder uiEventBuilder, @NonNullDecl Store<EntityStore> store) {
        var player = store.getComponent(ref, PlayerRef.getComponentType());
        var playerCanModify = canModify();
        uiCommandBuilder.append("Pages/Buuz135_SimpleClaims_EditParty.ui");
        uiCommandBuilder.set("#PartyInfo #PartyNameField.Value", this.info.getName());
        uiCommandBuilder.set("#PartyInfo #PartyNameField.IsReadOnly", !playerCanModify);
        uiEventBuilder.addEventBinding(CustomUIEventBindingType.ValueChanged, "#PartyNameField", EventData.of("@Name", "#PartyNameField.Value"), false);
        uiCommandBuilder.set("#PartyInfo #PartyDescriptionField.Value", this.info.getDescription());
        uiCommandBuilder.set("#PartyInfo #PartyDescriptionField.IsReadOnly", !playerCanModify);
        uiEventBuilder.addEventBinding(CustomUIEventBindingType.ValueChanged, "#PartyDescriptionField", EventData.of("@Description", "#PartyDescriptionField.Value"), false);
        uiEventBuilder.addEventBinding(CustomUIEventBindingType.Activating, "#SeeClaimedChunksButton", EventData.of("Button", "SeeClaimedChunks"), false);

        int i = 0;
        var members = this.info.getMembers();
        for (; i < members.length; i++) {
            uiCommandBuilder.append("#MemberEntries", "Pages/Buuz135_SimpleClaims_PartyMemberListEntry.ui");
            var isOwner = this.info.isOwner(members[i]);
            uiCommandBuilder.set("#MemberEntries[" + i + "] #MemberName.Text", ClaimManager.getInstance().getPlayerNameTracker().getPlayerName(members[i]));
            uiCommandBuilder.set("#MemberEntries[" + i + "] #MemberRole.Text", isOwner
                    ? TranslationHelper.rawTextOrEnglish("ui.simpleclaims.party.owner", this.playerRef)
                    : TranslationHelper.rawTextOrEnglish("ui.simpleclaims.party.member", this.playerRef));
            if (!isOwner) {
                uiCommandBuilder.set("#MemberEntries[" + i + "] #MemberRole.Background.Color", "#1a8dec83");
                uiCommandBuilder.set("#MemberEntries[" + i + "] #MemberRole.OutlineColor", "#1a8decde");
            }
            if (!isOwner && playerCanModify) {
                uiEventBuilder.addEventBinding(CustomUIEventBindingType.Activating, "#MemberEntries[" + i + "] #PermissionMemberButton", EventData.of("Button", "EditMemberPerms:" + members[i]), false);
            } else {
                uiCommandBuilder.set("#MemberEntries[" + i + "] #PermissionMemberButton.Disabled", true);
            }
            if (!playerCanModify || isOwner){
                uiCommandBuilder.set("#MemberEntries[" + i + "] #RemoveMemberButton.Disabled", true);
            } else {
                //uiEventBuilder.addEventBinding(CustomUIEventBindingType.SlotMouseExited, "#Members[" + i + "] #RemoveMemberButton", EventData.of("RemoveButtonAction", "Left:" + i), false);
                if (this.requestingConfirmation == i) {
                    uiCommandBuilder.set("#MemberEntries[" + i + "] #RemoveMemberButton.Text", TranslationHelper.rawTextOrEnglish("ui.simpleclaims.common.areYouSure", this.playerRef));
                    uiEventBuilder.addEventBinding(CustomUIEventBindingType.Activating, "#MemberEntries[" + i + "] #RemoveMemberButton", EventData.of("RemoveButtonAction", "Delete:" + members[i]), false);
                    uiEventBuilder.addEventBinding(CustomUIEventBindingType.MouseExited, "#MemberEntries[" + i + "] #RemoveMemberButton", EventData.of("RemoveButtonAction", "Click:-1"), false);
                } else {
                    uiEventBuilder.addEventBinding(CustomUIEventBindingType.Activating, "#MemberEntries[" + i + "] #RemoveMemberButton", EventData.of("RemoveButtonAction", "Click:" + i), false);
                }
            }
        }
        for (PartyInvite value : ClaimManager.getInstance().getPartyInvites().values()) {
            if (!value.party().equals(info.getId())) continue;
            uiCommandBuilder.append("#MemberEntries", "Pages/Buuz135_SimpleClaims_PartyMemberListEntry.ui");
            uiCommandBuilder.set("#MemberEntries[" + i + "] #MemberName.Text", ClaimManager.getInstance().getPlayerNameTracker().getPlayerName(value.recipient()));
            uiCommandBuilder.set("#MemberEntries[" + i + "] #MemberRole.Text", TranslationHelper.rawTextOrEnglish("ui.simpleclaims.party.pendingInvite", this.playerRef));

            uiCommandBuilder.set("#MemberEntries[" + i + "] #MemberRole.Background.Color", "#cac85383");
            uiCommandBuilder.set("#MemberEntries[" + i + "] #MemberRole.OutlineColor", "#cac853de");

            if (!playerCanModify) {
                uiCommandBuilder.set("#MemberEntries[" + i + "] #RemoveMemberButton.Disabled", true);
            } else {
                //uiEventBuilder.addEventBinding(CustomUIEventBindingType.SlotMouseExited, "#Members[" + i + "] #RemoveMemberButton", EventData.of("RemoveButtonAction", "Left:" + i), false);
                if (this.requestingConfirmation == i) {
                    uiCommandBuilder.set("#MemberEntries[" + i + "] #RemoveMemberButton.Text", TranslationHelper.rawTextOrEnglish("ui.simpleclaims.common.areYouSure", this.playerRef));
                    uiEventBuilder.addEventBinding(CustomUIEventBindingType.Activating, "#MemberEntries[" + i + "] #RemoveMemberButton", EventData.of("RemoveButtonAction", "DeleteInvite:" + value.recipient().toString()), false);
                    uiEventBuilder.addEventBinding(CustomUIEventBindingType.MouseExited, "#MemberEntries[" + i + "] #RemoveMemberButton", EventData.of("RemoveButtonAction", "Click:-1"), false);
                } else {
                    uiEventBuilder.addEventBinding(CustomUIEventBindingType.Activating, "#MemberEntries[" + i + "] #RemoveMemberButton", EventData.of("RemoveButtonAction", "Click:" + i), false);
                }
            }

            ++i;
        }

        for (UUID uuid : this.info.getPlayerAllies()) {
            uiCommandBuilder.append("#MemberEntries", "Pages/Buuz135_SimpleClaims_PartyMemberListEntry.ui");
            uiCommandBuilder.set("#MemberEntries[" + i + "] #MemberName.Text", ClaimManager.getInstance().getPlayerNameTracker().getPlayerName(uuid));
            uiCommandBuilder.set("#MemberEntries[" + i + "] #MemberRole.Text", "  " + TranslationHelper.rawTextOrEnglish("ui.simpleclaims.party.playerAlly", this.playerRef) + "  ");

            uiCommandBuilder.set("#MemberEntries[" + i + "] #MemberRole.Background.Color", "#5ab44e83");
            uiCommandBuilder.set("#MemberEntries[" + i + "] #MemberRole.OutlineColor", "#5ab44ede");

            if (playerCanModify) {
                uiEventBuilder.addEventBinding(CustomUIEventBindingType.Activating, "#MemberEntries[" + i + "] #PermissionMemberButton", EventData.of("Button", "EditMemberPerms:" + uuid.toString()), false);
            } else {
                uiCommandBuilder.set("#MemberEntries[" + i + "] #PermissionMemberButton.Disabled", true);
            }
            if (!playerCanModify) {
                uiCommandBuilder.set("#MemberEntries[" + i + "] #RemoveMemberButton.Disabled", true);
            } else {
                //uiEventBuilder.addEventBinding(CustomUIEventBindingType.SlotMouseExited, "#Members[" + i + "] #RemoveMemberButton", EventData.of("RemoveButtonAction", "Left:" + i), false);
                if (this.requestingConfirmation == i) {
                    uiCommandBuilder.set("#MemberEntries[" + i + "] #RemoveMemberButton.Text", TranslationHelper.rawTextOrEnglish("ui.simpleclaims.common.areYouSure", this.playerRef));
                    uiEventBuilder.addEventBinding(CustomUIEventBindingType.Activating, "#MemberEntries[" + i + "] #RemoveMemberButton", EventData.of("RemoveButtonAction", "DeleteAllyPlayer:" + uuid.toString()), false);
                    uiEventBuilder.addEventBinding(CustomUIEventBindingType.MouseExited, "#MemberEntries[" + i + "] #RemoveMemberButton", EventData.of("RemoveButtonAction", "Click:-1"), false);
                } else {
                    uiEventBuilder.addEventBinding(CustomUIEventBindingType.Activating, "#MemberEntries[" + i + "] #RemoveMemberButton", EventData.of("RemoveButtonAction", "Click:" + i), false);
                }
            }

            ++i;
        }

        for (UUID uuid : this.info.getPartyAllies()) {
            uiCommandBuilder.append("#MemberEntries", "Pages/Buuz135_SimpleClaims_PartyMemberListEntry.ui");
            String name = TranslationHelper.rawTextOrEnglish("ui.simpleclaims.party.unknownParty", this.playerRef);
            if (ClaimManager.getInstance().getParties().containsKey(uuid.toString())) {
                name = ClaimManager.getInstance().getParties().get(uuid.toString()).getName();
            }
            uiCommandBuilder.set("#MemberEntries[" + i + "] #MemberName.Text", name);
            uiCommandBuilder.set("#MemberEntries[" + i + "] #MemberRole.Text", TranslationHelper.rawTextOrEnglish("ui.simpleclaims.party.partyAlly", this.playerRef));

            uiCommandBuilder.set("#MemberEntries[" + i + "] #MemberRole.Background.Color", "#5ab44e83");
            uiCommandBuilder.set("#MemberEntries[" + i + "] #MemberRole.OutlineColor", "#5ab44ede");

            if (playerCanModify) {
                uiEventBuilder.addEventBinding(CustomUIEventBindingType.Activating, "#MemberEntries[" + i + "] #PermissionMemberButton", EventData.of("Button", "EditMemberPerms:" + uuid.toString()), false);
            } else {
                uiCommandBuilder.set("#MemberEntries[" + i + "] #PermissionMemberButton.Disabled", true);
            }
            if (!playerCanModify) {
                uiCommandBuilder.set("#MemberEntries[" + i + "] #RemoveMemberButton.Disabled", true);
            } else {
                //uiEventBuilder.addEventBinding(CustomUIEventBindingType.SlotMouseExited, "#Members[" + i + "] #RemoveMemberButton", EventData.of("RemoveButtonAction", "Left:" + i), false);
                if (this.requestingConfirmation == i) {
                    uiCommandBuilder.set("#MemberEntries[" + i + "] #RemoveMemberButton.Text", TranslationHelper.rawTextOrEnglish("ui.simpleclaims.common.areYouSure", this.playerRef));
                    uiEventBuilder.addEventBinding(CustomUIEventBindingType.Activating, "#MemberEntries[" + i + "] #RemoveMemberButton", EventData.of("RemoveButtonAction", "DeleteAllyParty:" + uuid.toString()), false);
                    uiEventBuilder.addEventBinding(CustomUIEventBindingType.MouseExited, "#MemberEntries[" + i + "] #RemoveMemberButton", EventData.of("RemoveButtonAction", "Click:-1"), false);
                } else {
                    uiEventBuilder.addEventBinding(CustomUIEventBindingType.Activating, "#MemberEntries[" + i + "] #RemoveMemberButton", EventData.of("RemoveButtonAction", "Click:" + i), false);
                }
            }

            ++i;
        }

        uiEventBuilder.addEventBinding(CustomUIEventBindingType.Activating, "#SaveChangesButton", EventData.of("Save", "true"), false);
        uiEventBuilder.addEventBinding(CustomUIEventBindingType.Activating, "#CancelButton", EventData.of("Cancel", "true"), false);

        uiCommandBuilder.set("#PlaceBlocksSetting #CheckBox.Value", this.info.isBlockPlaceEnabled());
        if (!isOpEdit)
            uiCommandBuilder.set("#PlaceBlocksSetting #CheckBox.Disabled", !playerCanModify || !Main.CONFIG.get().isAllowPartyPlaceBlockSetting());
        uiCommandBuilder.set("#BreakBlocksSetting #CheckBox.Value", this.info.isBlockBreakEnabled());
        if (!isOpEdit)
            uiCommandBuilder.set("#BreakBlocksSetting #CheckBox.Disabled", !playerCanModify || !Main.CONFIG.get().isAllowPartyBreakBlockSetting());
        uiCommandBuilder.set("#InteractBlocksSetting #CheckBox.Value",this.info.isBlockInteractEnabled());
        if (!isOpEdit) {
            uiCommandBuilder.set("#InteractBlocksSetting #CheckBox.Disabled", !playerCanModify || !Main.CONFIG.get().isAllowPartyInteractBlockSetting());
            uiCommandBuilder.set("#EditInteractButton.Disabled", !playerCanModify || !Main.CONFIG.get().isAllowPartyInteractBlockSetting());
        }
        uiCommandBuilder.set("#PVPSetting #CheckBox.Value", this.info.isPVPEnabled());
        if (!isOpEdit)
            uiCommandBuilder.set("#PVPSetting #CheckBox.Disabled", !playerCanModify || !Main.CONFIG.get().isAllowPartyPVPSetting());
        uiCommandBuilder.set("#AllowEntrySetting #CheckBox.Value", this.info.isAllowEntryEnabled());
        uiCommandBuilder.set("#AllowEntrySetting.Visible", Main.CONFIG.get().isEnableAlloyEntryTesting());
        if (!isOpEdit)
            uiCommandBuilder.set("#AllowEntrySetting #CheckBox.Disabled", !playerCanModify || !Main.CONFIG.get().isAllowPartyAllowEntrySetting());
        uiCommandBuilder.set("#FriendlyFireSetting #CheckBox.Value", this.info.isFriendlyFireEnabled());
        if (!isOpEdit)
            uiCommandBuilder.set("#FriendlyFireSetting #CheckBox.Disabled", !playerCanModify || !Main.CONFIG.get().isAllowPartyFriendlyFireSetting());

        uiEventBuilder.addEventBinding(CustomUIEventBindingType.ValueChanged, "#PlaceBlocksSetting #CheckBox", EventData.of("RemoveButtonAction", "PlaceBlocksSetting:0"), false);
        uiEventBuilder.addEventBinding(CustomUIEventBindingType.ValueChanged, "#BreakBlocksSetting #CheckBox", EventData.of("RemoveButtonAction", "BreakBlocksSetting:0"), false);
        uiEventBuilder.addEventBinding(CustomUIEventBindingType.ValueChanged, "#InteractBlocksSetting #CheckBox", EventData.of("RemoveButtonAction", "InteractBlocksSetting:0"), false);
        uiEventBuilder.addEventBinding(CustomUIEventBindingType.ValueChanged, "#PVPSetting #CheckBox", EventData.of("RemoveButtonAction", "PVPSetting:0"), false);
        uiEventBuilder.addEventBinding(CustomUIEventBindingType.ValueChanged, "#AllowEntrySetting #CheckBox", EventData.of("RemoveButtonAction", "AllowEntrySetting:0"), false);
        uiEventBuilder.addEventBinding(CustomUIEventBindingType.ValueChanged, "#FriendlyFireSetting #CheckBox", EventData.of("RemoveButtonAction", "FriendlyFireSetting:0"), false);
        uiEventBuilder.addEventBinding(CustomUIEventBindingType.Activating, "#EditInteractButton", EventData.of("Button", "EditInteract"), false);

        uiCommandBuilder.set("#ClaimColorPickerGroup #ClaimColorPicker.Value", String.format("#%06X", (0xFFFFFF & this.info.getColor())));
        //uiCommandBuilder.set("#ClaimColorPickerGroup #ClaimColorPicker.IsReadOnly", !playerCanModify);

        uiCommandBuilder.set("#ClaimedChunksInfo #ClaimedChunksCount.Text", " " + ClaimManager.getInstance().getAmountOfClaims(this.info) + "");
        uiCommandBuilder.set("#ClaimedChunksInfo #MaxChunksCount.Text",this.info.getMaxClaimAmount() + "");

        uiEventBuilder.addEventBinding(CustomUIEventBindingType.ValueChanged, "#ClaimColorPicker", EventData.of("@ClaimColor", "#ClaimColorPicker.Value"), false);

        //Invite Dropdowns
        var players = new ArrayList<>(Universe.get().getPlayers().stream().filter(playerRef1 -> ClaimManager.getInstance().getPartyFromPlayer(playerRef1.getUuid()) == null)
                .map(playerRef1 -> new DropdownEntryInfo(LocalizableString.fromString(playerRef1.getUsername()), playerRef1.getUuid().toString())).toList());
        uiCommandBuilder.set("#InviteDropdown.Entries", players);
        players = new ArrayList<>(Universe.get().getPlayers().stream().map(playerRef1 -> new DropdownEntryInfo(LocalizableString.fromString(playerRef1.getUsername()), playerRef1.getUuid().toString())).toList());
        var parties = ClaimManager.getInstance().getParties().values().stream().map(party -> new DropdownEntryInfo(LocalizableString.fromString("[PAR] " + party.getName()), party.getId().toString())).toList();
        players.addAll(parties);
        uiCommandBuilder.set("#AlliesDropdown.Entries", players);

        uiEventBuilder.addEventBinding(CustomUIEventBindingType.ValueChanged, "#InviteDropdown", EventData.of("@InviteDropdown", "#InviteDropdown.Value"), false);
        uiEventBuilder.addEventBinding(CustomUIEventBindingType.ValueChanged, "#AlliesDropdown", EventData.of("@AlliesDropdown", "#AlliesDropdown.Value"), false);
        uiEventBuilder.addEventBinding(CustomUIEventBindingType.Activating, "#ConfirmInviteButton", EventData.of("Button", "Invite"), false);
        uiEventBuilder.addEventBinding(CustomUIEventBindingType.Activating, "#ConfirmAlliesButton", EventData.of("Button", "Allies"), false);

        uiCommandBuilder.set("#ConfirmInviteButton.Disabled", !this.info.hasPermission(player.getUuid(), PartyOverrides.PARTY_PROTECTION_INVITE_PLAYERS) && !this.isOpEdit);
        uiCommandBuilder.set("#ConfirmAlliesButton.Disabled", !this.info.hasPermission(player.getUuid(), PartyOverrides.PARTY_PROTECTION_ADD_ALLIES) && !this.isOpEdit);
        uiCommandBuilder.set("#SeeClaimedChunksButton.Disabled", !this.info.hasPermission(player.getUuid(), PartyOverrides.PARTY_PROTECTION_CLAIM_UNCLAIM) && !this.isOpEdit);
    }

    public static class PartyInfoData {
        static final String KEY_NAME = "@Name";
        static final String KEY_DESCRIPTION = "@Description";
        static final String KEY_SAVE = "Save";
        static final String KEY_CANCEL = "Cancel";
        static final String KEY_REMOVE_BUTTON_ACTION = "RemoveButtonAction";
        static final String KEY_CLAIM_COLOR = "@ClaimColor";
        static final String KEY_INVITE_DROPDOWN = "@InviteDropdown";
        static final String KEY_ALLIES_DROPDOWN = "@AlliesDropdown";
        static final String KEY_BUTTON = "Button";

        public static final BuilderCodec<PartyInfoData> CODEC = BuilderCodec.<PartyInfoData>builder(PartyInfoData.class, PartyInfoData::new)
                .addField(new KeyedCodec<>(KEY_NAME, Codec.STRING), (searchGuiData, s) -> searchGuiData.name = s, searchGuiData -> searchGuiData.name)
                .addField(new KeyedCodec<>(KEY_DESCRIPTION, Codec.STRING), (searchGuiData, s) -> searchGuiData.description = s, searchGuiData -> searchGuiData.description)
                .addField(new KeyedCodec<>(KEY_SAVE, Codec.STRING), (searchGuiData, s) -> searchGuiData.save = s, searchGuiData -> searchGuiData.save)
                .addField(new KeyedCodec<>(KEY_CANCEL, Codec.STRING), (searchGuiData, s) -> searchGuiData.cancel = s, searchGuiData -> searchGuiData.cancel)
                .addField(new KeyedCodec<>(KEY_REMOVE_BUTTON_ACTION, Codec.STRING), (searchGuiData, s) -> searchGuiData.removeButtonAction = s, searchGuiData -> searchGuiData.removeButtonAction)
                .addField(new KeyedCodec<>(KEY_CLAIM_COLOR, Codec.STRING), (searchGuiData, s) -> searchGuiData.claimColor = s, searchGuiData -> searchGuiData.claimColor)
                .addField(new KeyedCodec<>(KEY_INVITE_DROPDOWN, Codec.STRING), (searchGuiData, s) -> searchGuiData.inviteDropdown = s, searchGuiData -> searchGuiData.inviteDropdown)
                .addField(new KeyedCodec<>(KEY_ALLIES_DROPDOWN, Codec.STRING), (searchGuiData, s) -> searchGuiData.alliesDropdown = s, searchGuiData -> searchGuiData.alliesDropdown)
                .addField(new KeyedCodec<>(KEY_BUTTON, Codec.STRING), (searchGuiData, s) -> searchGuiData.button = s, searchGuiData -> searchGuiData.button)
                .build();

        private String name;
        private String description;
        private String save;
        private String cancel;
        private String removeButtonAction;
        private String claimColor;
        private String inviteDropdown;
        private String alliesDropdown;
        private String button;

        @Override
        public String toString() {
            return "PartyInfoData{" +
                    "name='" + name + '\'' +
                    ", description='" + description + '\'' +
                    ", save='" + save + '\'' +
                    ", cancel='" + cancel + '\'' +
                    ", removeButtonAction='" + removeButtonAction + '\'' +
                    ", claimColor='" + claimColor + '\'' +
                    '}';
        }
    }
}
