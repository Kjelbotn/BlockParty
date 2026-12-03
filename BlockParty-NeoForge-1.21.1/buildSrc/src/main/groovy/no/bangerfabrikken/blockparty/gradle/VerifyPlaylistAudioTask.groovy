package no.bangerfabrikken.blockparty.gradle

import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.CacheableTask
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputFiles
import org.gradle.api.tasks.InputFile
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import org.gradle.api.tasks.Internal

@CacheableTask
abstract class VerifyPlaylistAudioTask extends DefaultTask {
    @InputFiles
    @PathSensitive(PathSensitivity.RELATIVE)
    abstract ConfigurableFileCollection getAudioFiles()

    @InputFiles
    @PathSensitive(PathSensitivity.RELATIVE)
    abstract ConfigurableFileCollection getPlaylistFiles()

    @InputFile
    @PathSensitive(PathSensitivity.RELATIVE)
    abstract RegularFileProperty getVerifierScript()

    @Input
    abstract Property<Boolean> getSkipVerification()

    @Input
    abstract Property<String> getNormalizationProfile()

    @Internal
    abstract DirectoryProperty getAudioCacheDirectory()

    @OutputDirectory
    abstract DirectoryProperty getOutputDirectory()

    @TaskAction
    void verifyPlaylistAudio() {
        def files = playlistFiles.files
        def mainPlaylist = files.find { it.name == "music_playlist.json" }
        def xmasPlaylist = files.find { it.name == "xmas_music_playlist.json" }
        def soundEvents = files.find { it.name == "sounds.json" }
        if (!mainPlaylist || !xmasPlaylist || !soundEvents) {
            throw new GradleException("Required playlist or sound-event input is missing.")
        }

        def command = [
            "python3",
            verifierScript.get().asFile.absolutePath,
            "--main-playlist", mainPlaylist.absolutePath,
            "--xmas-playlist", xmasPlaylist.absolutePath,
            "--sound-events", soundEvents.absolutePath,
            "--music-dir", project.file("src/main/resources/assets/blockparty/sounds/music").absolutePath,
            "--output-dir", outputDirectory.get().asFile.absolutePath,
            "--cache-dir", audioCacheDirectory.get().asFile.absolutePath,
            "--profile", normalizationProfile.get()
        ]
        if (skipVerification.get()) {
            command.add("--skip-verification")
        }

        def process = new ProcessBuilder(command)
            .directory(project.projectDir)
            .inheritIO()
            .start()
        int exitCode = process.waitFor()
        if (exitCode != 0) {
            throw new GradleException("Playlist audio verification failed (exit code ${exitCode}).")
        }
    }
}
