package com.example.tyuiuclient

data class Lesson(
    val week: String,      // "both", "odd", "even"
    val subgroup: String,  // "all", "1", "2"
    val raw: String
)

data class TimeSlot(
    val time: String,
    val lessons: List<Lesson>
)

data class CourseItem(
    val id: String,
    val title: String,
    val url: String
)

data class DaySchedule(
    val dayName: String,
    val slots: List<TimeSlot>
)

data class CourseActivity(
    val title: String,
    val type: String,
    val url: String
)

data class CourseSection(
    val title: String,
    val activities: List<CourseActivity>
)

data class AssignmentDetail(
    val title: String,
    val description: String,
    val statusRows: List<Pair<String, String>>,
    val url: String,
    val summary: AssignmentSummary = AssignmentSummary(),
    val descriptionFiles: List<AssignmentDescriptionLink> = emptyList(),
    val descriptionInlineLinks: List<AssignmentInlineLink> = emptyList(),
    val comments: List<AssignmentComments> = emptyList(),
    val submissionFileRows: List<AssignmentSubmissionFileRow> = emptyList()
)

data class CourseGradeOverview(
    val courseId: String,
    val courseTitle: String,
    val grade: String,
    val reportUrl: String
)

data class GradeItem(
    val name: String,
    val grade: String,
    val range: String,
    val percentage: String,
    val isTotal: Boolean,
    val activityUrl: String = ""
)

data class UpcomingEvent(
    val title: String,
    val date: String,
    val type: String,
    val url: String
)