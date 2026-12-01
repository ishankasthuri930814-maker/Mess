package com.example.data

data class OfficialSearchedOfficer(
    val registerId: Long = 0,
    val nationalId: String = "",
    val name: String = "",
    val rank: String = "",
    val regimentalNumber: String = "",
    val stationName: String = "",
    val identityNumber: String = "",
    val enlistDate: String = "",
    val reportedDate: String = ""
)
