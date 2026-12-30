// Copyright 2026 Amazon.com, Inc. or its affiliates. All Rights Reserved.
// SPDX-License-Identifier: Apache-2.0

package software.aws.toolkits.jetbrains.utils

import com.intellij.openapi.Disposable
import com.intellij.openapi.project.Project
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.openapi.vfs.impl.http.HttpVirtualFile
import com.intellij.testFramework.runInEdtAndGet
import com.jetbrains.jsonSchema.ide.JsonSchemaService
import org.assertj.core.api.Assertions.assertThat
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * Downloads the remote JSON schemas mapped to [file]. The test framework does not download HTTP based schemas by itself.
 */
@Suppress("UNUSED_PARAMETER")
fun loadRemoteJsonSchemas(project: Project, file: VirtualFile, disposable: Disposable) {
    val schemas = runInEdtAndGet {
        JsonSchemaService.Impl.get(project).getSchemaFilesForFile(file)
    }
    assertThat(schemas).isNotEmpty

    val wait = CountDownLatch(schemas.size)
    schemas.forEach {
        if (it is HttpVirtualFile) {
            it.refresh(false, false) { wait.countDown() }
        } else {
            wait.countDown()
        }
    }

    assertThat(wait.await(10, TimeUnit.SECONDS)).describedAs("remote schemas downloaded").isTrue
}
