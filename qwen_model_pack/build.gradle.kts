plugins {
    id("com.android.asset-pack")
}

assetPack {
    packName.set("qwen_model_pack")
    dynamicDelivery {
        deliveryType.set("install-time")
    }
}
