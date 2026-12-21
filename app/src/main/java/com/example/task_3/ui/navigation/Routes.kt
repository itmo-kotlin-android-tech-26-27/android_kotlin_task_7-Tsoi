package com.example.task_3.ui.navigation

import android.net.Uri

object Routes {
    const val SECTIONS = "sections"
    const val COACHES = "coaches"
    const val REMINDERS = "reminders"
    const val PROFILE = "profile"
    const val SECTION_ID = "sectionId"
    const val GROUP_ID = "groupId"
    const val STUDENT = "student/{studentId}"

    fun student(id: String) = "student/" + Uri.encode(id)

    const val SECTION = "section/{sectionId}"
    const val LOCATION = "location/{sectionId}"
    const val GROUP = "section/{sectionId}/group/{groupId}"

    fun location(sectionId: String) = "location/${Uri.encode(sectionId)}"

    fun section(sectionId: String) = "section/${Uri.encode(sectionId)}"

    fun group(sectionId: String, groupId: String) =
        "section/${Uri.encode(sectionId)}/group/${Uri.encode(groupId)}"
}
