// Copyright 2026 Amazon.com, Inc. or its affiliates. All Rights Reserved.
// SPDX-License-Identifier: Apache-2.0

package software.aws.toolkits.jetbrains.utils

import com.intellij.openapi.Disposable
import com.intellij.openapi.project.Project
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.testFramework.TestModeFlags
import com.intellij.testFramework.runInEdtAndGet
import com.intellij.util.WaitFor
import com.jetbrains.jsonSchema.ide.JsonSchemaService
import com.jetbrains.jsonSchema.remote.JsonFileResolver
import org.assertj.core.api.Assertions.assertThat

/**
 * Downloads the remote JSON schemas mapped to [file]. From 2026.3 remote schemas are off in unit tests unless
 * [JsonFileResolver.REMOTE_ENABLED_IN_TESTS] is set. The first lookup starts the download, and the schema is mapped once it is cached.
 */
fun loadRemoteJsonSchemas(project: Project, file: VirtualFile, disposable: Disposable) {
    TestModeFlags.set(JsonFileResolver.REMOTE_ENABLED_IN_TESTS, true, disposable)

    val schemaService = JsonSchemaService.Impl.get(project)
    val loaded = object : WaitFor(10_000) {
        override fun condition(): Boolean = runInEdtAndGet { schemaService.getSchemaFilesForFile(file) }.isNotEmpty()
    }.isConditionRealized

    assertThat(loaded).describedAs("remote schemas downloaded").isTrue
}
