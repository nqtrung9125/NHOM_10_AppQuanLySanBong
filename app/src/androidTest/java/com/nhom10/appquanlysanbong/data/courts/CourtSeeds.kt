package com.nhom10.appquanlysanbong.data.courts

import com.nhom10.appquanlysanbong.data.Sport

// Danh sách sân chuẩn theo CSDL SQL Server (bảng SAN, LOAI_SAN, MON_THE_THAO)
internal val demoCourts = listOf(
    newCourt("SAN_CL01", "Sân cầu lông 01", Sport.BADMINTON, 4, 150_000, 250_000, 300_000, true),
    newCourt("SAN_CL02", "Sân cầu lông 02", Sport.BADMINTON, 4, 150_000, 250_000, 300_000, true),
    newCourt("SAN_PB01", "Sân pickleball 01", Sport.PICKLEBALL, 4, 300_000, 350_000, 400_000, true),
    newCourt("SAN_PB02", "Sân pickleball 02", Sport.PICKLEBALL, 4, 300_000, 350_000, 400_000, true),
    newCourt("SAN_BC01", "Sân bóng rổ 01", Sport.VOLLEYBALL, 12, 800_000, 800_000, 800_000, true),
    newCourt("SAN_5A", "Sân bóng đá 5A", Sport.FOOTBALL, 5, 350_000, 500_000, 500_000, true),
    newCourt("SAN_7A", "Sân bóng đá 7A", Sport.FOOTBALL, 7, 550_000, 800_000, 800_000, true),
    newCourt("SAN_11A", "Sân bóng đá 11A", Sport.FOOTBALL, 11, 900_000, 1_200_000, 1_200_000, true)
)
