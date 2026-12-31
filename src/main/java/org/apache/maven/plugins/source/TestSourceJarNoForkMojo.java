/*
 * Licensed to the Apache Software Foundation (ASF) under one
 * or more contributor license agreements.  See the NOTICE file
 * distributed with this work for additional information
 * regarding copyright ownership.  The ASF licenses this file
 * to you under the Apache License, Version 2.0 (the
 * "License"); you may not use this file except in compliance
 * with the License.  You may obtain a copy of the License at
 *
 *   http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing,
 * software distributed under the License is distributed on an
 * "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY
 * KIND, either express or implied.  See the License for the
 * specific language governing permissions and limitations
 * under the License.
 */
package org.apache.maven.plugins.source;

import java.nio.file.Path;
import java.util.Collections;
import java.util.List;

import org.apache.maven.api.Language;
import org.apache.maven.api.Project;
import org.apache.maven.api.ProjectScope;
import org.apache.maven.api.SourceRoot;
import org.apache.maven.api.Type;
import org.apache.maven.api.plugin.annotations.Mojo;
import org.apache.maven.api.plugin.annotations.Parameter;

/**
 * Bundles test sources into a JAR without forking the build lifecycle.
 *
 * <p>Use this goal when configuring an execution in the POM. Its default phase is <code>package</code>,
 * so it includes test sources registered during <code>generate-test-sources</code>
 * without running earlier phases again.</p>
 *
 * @since 2.1
 */
@Mojo(name = "test-jar-no-fork", defaultPhase = "package")
public class TestSourceJarNoForkMojo extends AbstractSourceJarMojo {
    /**
     * @since 2.2
     */
    @Parameter(property = "maven.source.test.classifier", defaultValue = "test-sources")
    protected String classifier;

    /**
     * {@inheritDoc}
     */
    protected List<Path> getSources(Project p) {
        return projectManager
                .getEnabledSourceRoots(p, ProjectScope.TEST, Language.JAVA_FAMILY)
                .map(SourceRoot::directory)
                .toList();
    }

    /**
     * {@inheritDoc}
     */
    protected List<SourceRoot> getResources(Project p) {
        if (excludeResources) {
            return Collections.emptyList();
        }

        return projectManager
                .getEnabledSourceRoots(p, ProjectScope.TEST, Language.RESOURCES)
                .toList();
    }

    /**
     * {@inheritDoc}
     */
    protected String getClassifier() {
        return classifier;
    }

    /**
     * @return The type {@code test-java-source}
     */
    @Override
    protected String getType() {
        return Type.TEST_JAVA_SOURCE;
    }

    @Override
    ProjectScope getScope() {
        return ProjectScope.TEST;
    }
}
