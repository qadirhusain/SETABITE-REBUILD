package com.setabite.backend.influencer.enums;

public enum ShopScope {
    INCLUDED,      // same city + fee plan ki limit ke andar ("Plan mein shamil")
    SAME_CITY,     // same city, kisi bhi fee ke
    OTHER_CITY     // doosri city (travel kharcha alag)
}