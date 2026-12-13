package com.buuz135.simpleclaims.util;

import net.luckperms.api.LuckPermsProvider;
import net.luckperms.api.event.group.GroupDataRecalculateEvent;
import net.luckperms.api.event.user.UserDataRecalculateEvent;
import net.luckperms.api.model.group.Group;
import net.luckperms.api.model.user.User;
import net.luckperms.api.node.NodeType;
import net.luckperms.api.node.types.PermissionNode;
import net.luckperms.api.query.QueryMode;
import net.luckperms.api.query.QueryOptions;

import javax.annotation.Nullable;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class LuckPermsHelper {

    private static final Set<UUID> LOADING = ConcurrentHashMap.newKeySet();

    static {
        var eventBus = LuckPermsProvider.get().getEventBus();
        eventBus.subscribe(UserDataRecalculateEvent.class, event -> Permissions.invalidate(event.getUser().getUniqueId()));
        eventBus.subscribe(GroupDataRecalculateEvent.class, event -> Permissions.invalidateAll());
    }

    @Nullable
    public static HashSet<String> getPerms(UUID uuid) {
        var userManager = LuckPermsProvider.get().getUserManager();
        User user = userManager.getUser(uuid);
        if (user == null) {
            if (LOADING.add(uuid)) {
                userManager.loadUser(uuid).whenComplete((loaded, throwable) -> {
                    LOADING.remove(uuid);
                    if (loaded != null) Permissions.update(uuid, getPerms(loaded));
                });
            }
            return null;
        }
        return getPerms(user);
    }

    private static HashSet<String> getPerms(User user) {
        var list = new HashSet<String>();
        user.getNodes(NodeType.PERMISSION).stream().map(PermissionNode::getPermission).forEach(list::add);
        for (Group inheritedGroup : user.getInheritedGroups(QueryOptions.builder(QueryMode.NON_CONTEXTUAL).build())) {
            inheritedGroup.getNodes(NodeType.PERMISSION).stream().map(PermissionNode::getPermission).forEach(list::add);
        }
        return list;
    }
}
