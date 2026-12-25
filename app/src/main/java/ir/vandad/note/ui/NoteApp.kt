package ir.vandad.note.ui

import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import ir.vandad.note.ui.course.CourseRoute
import ir.vandad.note.ui.courses.CoursesRoute
import ir.vandad.note.ui.editor.EditorRoute

const val COURSES_ROUTE = "courses"
const val COURSE_ROUTE = "course/{courseId}"
const val EDITOR_ROUTE = "editor/{courseId}/{noteId}"

fun courseRoute(courseId: String): String = "course/${Uri.encode(courseId)}"

fun editorRoute(courseId: String, noteId: String): String =
    "editor/${Uri.encode(courseId)}/${Uri.encode(noteId)}"

@Composable
fun NoteApp() {
    val navController = rememberNavController()

    NavHost(
        navController = navController,
        startDestination = COURSES_ROUTE,
    ) {
        composable(COURSES_ROUTE) {
            CoursesRoute(
                onOpenCourse = { course -> navController.navigate(courseRoute(course.id)) },
            )
        }
        composable(
            route = COURSE_ROUTE,
            arguments = listOf(navArgument("courseId") { type = NavType.StringType }),
        ) { entry ->
            val courseId = entry.arguments?.getString("courseId").orEmpty()
            CourseRoute(
                courseId = courseId,
                onBack = { navController.popBackStack() },
                onOpenNote = { noteId -> navController.navigate(editorRoute(courseId, noteId)) },
            )
        }
        composable(
            route = EDITOR_ROUTE,
            arguments = listOf(
                navArgument("courseId") { type = NavType.StringType },
                navArgument("noteId") { type = NavType.StringType },
            ),
        ) { entry ->
            val courseId = entry.arguments?.getString("courseId").orEmpty()
            val noteId = entry.arguments?.getString("noteId").orEmpty()
            EditorRoute(
                courseId = courseId,
                noteId = noteId,
                onBack = { navController.popBackStack() },
            )
        }
    }
}
