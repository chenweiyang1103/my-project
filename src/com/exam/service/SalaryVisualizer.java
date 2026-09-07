package com.exam.service;

/**
 * 未来年薪「具象化」——把抽象的年薪数字，翻译成有画面感的具体商品。
 *
 * 让「毕业年薪 25 万」不再是一个干巴巴的数字，而是：
 *   「一年一辆小米SU7 🚗，每月两台 iPhone、一百多顿火锅、一千多杯奶茶」。
 * 用真实、可感知、有冲击力的等价物，让愿景墙的年薪真正"哇"出来。
 */
public class SalaryVisualizer {

    /** 单个具象商品 */
    public static class Good {
        public final String emoji;
        public final String name;
        public final long price;   // 单价（元）
        public final String url;   // 官网链接（商品可空；车用于跳官网 3D 展示）
        public final String dc3d;  // 懂车帝 3D 看车链接（车用，能看内饰；商品为空）
        public final String img;   // 车图剪影（轿车/SUV/跑车）；商品为空

        public Good(String emoji, String name, long price) {
            this(emoji, name, price, "", "", "");
        }
        public Good(String emoji, String name, long price, String url) {
            this(emoji, name, price, url, "", "");
        }
        public Good(String emoji, String name, long price, String url, String dc3d) {
            this(emoji, name, price, url, dc3d, "");
        }
        public Good(String emoji, String name, long price, String url, String dc3d, String img) {
            this.emoji = emoji;
            this.name = name;
            this.price = price;
            this.url = url;
            this.dc3d = dc3d;
            this.img = img;
        }
    }

    /** 轿车 / SUV / 跑车剪影：愿景墙车图按车型区分，不再所有车都显示同一张 */
    private static final String IMG_SEDAN = "images/goods/car-sedan.svg";
    private static final String IMG_SUV = "images/goods/car-suv.svg";
    private static final String IMG_SPORT = "images/goods/car-sport.svg";

    /** 年度大件（一眼震撼）：同价位座驾车池（~20万档），每次随机一辆 */
    public static final Good[] CARS = {
        car("🚗", "小米SU7", 215_900L, "https://www.xiaomiev.com/su7", 6187, IMG_SEDAN),
        car("🚗", "小米YU7", 249_900L, "https://www.xiaomiev.com/yu7", 20041, IMG_SUV),
        car("🚗", "特斯拉 Model 3", 231_900L, "https://www.tesla.cn/model3", 0, IMG_SEDAN),
        car("🚗", "比亚迪 汉EV", 209_800L, "https://www.bydauto.com.cn/pc/carDetail/?id=38", 0, IMG_SEDAN),
        car("🚗", "问界 M7", 249_800L, "https://aito.auto/model/m7-new/configuration/", 0, IMG_SUV),
        car("🚗", "小鹏 P7+", 198_800L, "https://www.xiaopeng.com/p7_plus_2026.html", 0, IMG_SEDAN),
        car("🚗", "理想 L6", 249_800L, "https://www.lixiang.com/l6", 0, IMG_SUV),
        car("🚗", "凯迪拉克 CT5", 245_900L, "https://www.cadillac.com.cn/m/car/ct5", 3736, IMG_SEDAN),
        car("🚗", "奔驰 C260L", 355_800L, "https://www.mercedes-benz.com.cn/vehicles/sedan/c-class-l-sport.html", 212, IMG_SEDAN),
        car("🚗", "奔驰 E300L", 499_800L, "https://www.mercedes-benz.com.cn/vehicles/sedan/e-class-l-sport.html", 214, IMG_SEDAN),
        car("🚗", "奥迪 A6L", 300_000L, "https://www.audi.cn/", 99, IMG_SEDAN),
        car("🚗", "宝马 M4", 980_000L, "https://www.bmw.com.cn/", 136, IMG_SPORT),
    };

    /** 造一辆车：seriesId > 0 时用懂车帝 3D 内饰看车直达链接；否则 3D 链接留空（前端自动隐藏 3D 按钮） */
    private static Good car(String emoji, String name, long price, String officialUrl, int seriesId, String img) {
        String dc3d = seriesId > 0
                ? "https://m.dcdapp.com/motor/inapp/pano-new/inner.html?series_id=" + seriesId
                : "";
        return new Good(emoji, name, price, officialUrl, dc3d, img);
    }

    /** 手机（用于"已攒下"换算） */
    public static final Good IPHONE = new Good("📱", "iPhone 16 Pro Max", 9_999L, "https://www.apple.com.cn/iphone-16-pro/");

    /** 具象化商品池（每次随机抽取，覆盖大件到小确幸，冲击力从高到低；有官网的商品带链接） */
    public static final Good[] GOODS_POOL = {
        IPHONE,
        new Good("💻", "MacBook Pro", 19_999L, "https://www.apple.com.cn/macbook-pro/"),
        new Good("✈️", "出国旅行", 20_000L),
        new Good("⌚", "Apple Watch", 3_199L, "https://www.apple.com.cn/watch/"),
        new Good("🎧", "AirPods Pro", 1_899L, "https://www.apple.com.cn/airpods-pro/"),
        new Good("🎮", "PS5 Pro", 5_199L, "https://www.playstation.com/zh-hans-cn/ps5/"),
        new Good("🖥️", "RTX 5090 显卡", 15_999L, "https://www.nvidia.cn/geforce/graphics-cards/rtx-5090/"),
        new Good("📷", "全画幅相机", 12_000L),
        new Good("🎤", "周杰伦演唱会", 1_000L),
        new Good("👟", "AJ 球鞋", 1_299L, "https://www.nike.com.cn/"),
        new Good("👜", "轻奢包包", 8_000L),
        new Good("🏨", "五星酒店一晚", 2_000L),
        new Good("🍲", "一顿火锅", 150L),
        new Good("🧋", "一杯奶茶", 20L),
        new Good("☕", "一杯星巴克", 35L),
        new Good("🎬", "一场电影", 45L),
    };

    /** 某个金额能买多少件（向下取整） */
    public static int count(long amountYuan, long priceYuan) {
        if (amountYuan <= 0 || priceYuan <= 0) return 0;
        return (int) (amountYuan / priceYuan);
    }

    private SalaryVisualizer() {}
}
