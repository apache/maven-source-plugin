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

import javax.inject.Inject;
import javax.inject.Named;

import java.util.Collections;
import java.util.List;

import org.apache.maven.model.Resource;
import org.apache.maven.plugins.annotations.LifecyclePhase;
import org.apache.maven.plugins.annotations.Mojo;
import org.apache.maven.plugins.annotations.Parameter;
import org.apache.maven.project.MavenProject;
import org.apache.maven.project.MavenProjectHelper;
import org.codehaus.plexus.archiver.jar.JarArchiver;

/**
 * Bundles test sources into a JAR without forking the build lifecycle.
 *
 * <p>Use this goal when configuring an execution in the POM. Its default phase is <code>package</code>,
 * so it includes test sources registered during <code>generate-test-sources</code>
 * without running earlier phases again.</p>
 *
 * @since 2.1
 */
@Mojo(name = "test-jar-no-fork", defaultPhase = LifecyclePhase.PACKAGE, threadSafe = true)
public class TestSourceJarNoForkMojo extends AbstractSourceJarMojo {
    @Inject
    public TestSourceJarNoForkMojo(MavenProjectHelper projectHelper, @Named("jar") JarArchiver jarArchiver) {
        super(projectHelper, jarArchiver);
    }

    /**
     * @since 2.2
     */
    @Parameter(property = "maven.source.test.classifier", defaultValue = "test-sources")
    protected String classifier;

    /**
     * {@inheritDoc}
     */
    @Override
    protected List<String> getSources(MavenProject p) {
        return p.getTestCompileSourceRoots();
    }

    /**
     * {@inheritDoc}
     */
    @Override
    protected List<Resource> getResources(MavenProject p) {
        if (excludeResources) {
            return Collections.emptyList();
        }

        return p.getTestResources();
    }

    /**
     * {@inheritDoc}
     */
    @Override
    protected String getClassifier() {
        return classifier;
    }
}
