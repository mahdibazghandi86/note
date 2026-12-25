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
import ir.vandad.note.ui.export.ExportRoute
import ir.vandad.note.ui.search.SearchRoute
import ir.vandad.note.ui.settings.SettingsRoute

const val COURSES_ROUTE = "courses"
const val COURSE_ROUTE = "course/{courseId}"
const val EDITOR_ROUTE = "editor/{courseId}/{noteId}"
const val EXPORT_ROUTE = "export/{courseId}"
const val SEARCH_ROUTE = "search"
const val SETTINGS_ROUTE = "settings"

fun courseRoute(courseId: String): String = "course/${Uri.encode(courseId)}"

fun editorRoute(courseId: String, noteId: String): String =
    "editor/${Uri.encode(courseId)}/${Uri.encode(noteId)}"

fun exportRoute(courseId: String): String = "export/${Uri.encode(courseId)}"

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
                onOpenSearch = { navController.navigate(SEARCH_ROUTE) },
                onOpenSettings = { navController.navigate(SETTINGS_ROUTE) },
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
                onOpenExport = { navController.navigate(exportRoute(courseId)) },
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
        composable(
            route = EXPORT_ROUTE,
            arguments = listOf(navArgument("courseId") { type = NavType.StringType }),
        ) { entry ->
            val courseId = entry.arguments?.getString("courseId").orEmpty()
            ExportRoute(
                courseId = courseId,
                onBack = { navController.popBackStack() },
            )
        }
        composable(SEARCH_ROUTE) {
            SearchRoute(
                onBack = { navController.popBackStack() },
                onOpenNote = { courseId, noteId ->
                    navController.navigate(editorRoute(courseId, noteId))
                },
            )
        }
        composable(SETTINGS_ROUTE) {
            SettingsRoute(onBack = { navController.popBackStack() })
        }
    }
}
