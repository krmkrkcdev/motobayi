package com.motobayi.identity.domain;

/**
 * Uygulamadaki bir ekran. Sayfalar koddan gelir (frontend route'ları ile eşleşir), bu yüzden
 * admin ekranından eklenmez; migration ile tanımlanır. Admin yalnızca rollere atar.
 *
 * @param maxLevel     bu sayfada anlamlı olan en yüksek seviye (ör. raporlar sadece VIEW)
 * @param platformOnly yalnızca platform rollerine verilebilir (ör. rol yönetimi)
 */
public record Page(String code, String title, String path, String module, int sortOrder,
                   PermissionLevel maxLevel, boolean platformOnly) {
}
