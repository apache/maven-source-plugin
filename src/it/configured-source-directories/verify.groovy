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

import java.util.jar.JarFile

def prefix = 'target/configured-source-directories-1.0-SNAPSHOT'
new JarFile(new File(basedir, "${prefix}-sources.jar")).withCloseable { jar ->
    assert jar.getEntry('Custom.java') != null
    assert jar.getEntry('MyClass.java') == null
    assert jar.getEntry('TestOnly.java') == null
}

new JarFile(new File(basedir, "${prefix}-test-sources.jar")).withCloseable { jar ->
    assert jar.getEntry('TestOnly.java') != null
    assert jar.getEntry('Custom.java') == null
}

def missingDir = new File(basedir, 'src/missing')
assert new File(basedir, 'build.log').readLines().any { line ->
    line.contains("[WARNING] Skipping invalid source directory: ${missingDir}")
}
