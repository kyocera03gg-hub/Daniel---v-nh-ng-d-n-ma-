package com.example.data.model

object DefaultSeeds {
    val defaultWallets = listOf(
        Wallet(id = "w1", name = "Tiền mặt", kind = "cash", open = 0L),
        Wallet(id = "w2", name = "Ngân hàng", kind = "bank", open = 0L),
    )

    val defaultCategories = listOf(
        Category(
            id = "an",
            name = "Ăn uống",
            type = "expense",
            color = "#f59e0b",
            kw = listOf(
                "an sang", "an trua", "an toi", "do an", "ca phe", "cafe", "cf", "tra sua", "tra da",
                "com", "pho", "bun", "banh", "banh mi", "quan an", "nha hang", "grabfood", "shopeefood",
                "highlands", "starbucks", "lau", "nhau", "bia", "rau", "thit", "che", "kem", "hai san",
                "mi", "do uong", "nuoc loc", "nuoc ngot", "nuoc suoi"
            ),
        ),
        Category(
            id = "dilai",
            name = "Di chuyển",
            type = "expense",
            color = "#3b82f6",
            kw = listOf(
                "grab", "gojek", "taxi", "xang", "gui xe", "ve xe", "ve tau", "may bay", "xe om",
                "vexere", "rua xe", "sua xe", "bus", "do xe", "phi cau duong", "xe"
            ),
        ),
        Category(
            id = "nha",
            name = "Nhà ở & hóa đơn",
            type = "expense",
            color = "#8b5cf6",
            kw = listOf(
                "tien nha", "thue nha", "tien dien", "tien nuoc", "nuoc sinh hoat", "internet", "wifi",
                "gas", "dien thoai", "hoa don", "chung cu", "phi quan ly", "tien rac", "dien", "tro"
            ),
        ),
        Category(
            id = "muasam",
            name = "Mua sắm",
            type = "expense",
            color = "#ec4899",
            kw = listOf(
                "mua sam", "quan ao", "shopee", "lazada", "tiki", "sieu thi", "do dung", "tap hoa",
                "trang phuc", "giay", "dep", "ao", "mua"
            ),
        ),
        Category(
            id = "giaitri",
            name = "Giải trí",
            type = "expense",
            color = "#14b8a6",
            kw = listOf(
                "phim", "netflix", "spotify", "youtube", "game", "karaoke", "cgv", "du lich",
                "nhac", "khach san", "bieu dien", "chup anh", "bar", "di choi"
            ),
        ),
        Category(
            id = "suckhoe",
            name = "Sức khỏe",
            type = "expense",
            color = "#ef4444",
            kw = listOf("thuoc", "benh vien", "kham benh", "kham", "nha thuoc", "gym", "bac si", "xet nghiem", "vitamin"),
        ),
        Category(
            id = "khac",
            name = "Khác",
            type = "expense",
            color = "#64748b",
            kw = emptyList(),
        ),
        Category(
            id = "luong",
            name = "Lương",
            type = "income",
            color = "#22d3a0",
            kw = listOf("luong", "salary", "tien luong", "luong thang", "tro cap"),
        ),
        Category(
            id = "thuong",
            name = "Thưởng",
            type = "income",
            color = "#22c55e",
            kw = listOf("thuong", "bonus", "thuong tet"),
        ),
        Category(
            id = "thukhac",
            name = "Thu khác",
            type = "income",
            color = "#38bdf8",
            kw = listOf(
                "freelance", "ban hang", "doanh thu", "hoa hong", "tien lai", "cho thue",
                "hoan tien", "tien ve", "duoc chuyen", "nhan tien", "nhan", "lam them"
            ),
        ),
    )

    val flexCatIds = setOf("an", "dilai", "giaitri", "muasam", "khac")

    val kindLabels = mapOf(
        "cash" to "Tiền mặt",
        "bank" to "Ngân hàng",
        "credit" to "Thẻ tín dụng",
        "deposit" to "Tiền gửi",
    )

    val goalTypeLabels = mapOf(
        "emergency" to "Quỹ dự phòng",
        "travel" to "Du lịch",
        "purchase" to "Mua sắm lớn",
        "study" to "Học tập",
        "other" to "Khác",
    )
}
