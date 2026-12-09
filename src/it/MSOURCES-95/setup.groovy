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

import java.nio.file.Files

// A failed run is repeated in this directory: start it without the archives of the run before.
new File(basedir, 'target').deleteDir()

// Empty directories, which Git does not track: one below the sources, as an IDE may leave it behind, and one that is
// all that the includes of a resource directory select.
Files.createDirectories(new File(basedir, 'src/main/java/target/generated-sources/annotations').toPath())
Files.createDirectories(new File(basedir, 'src/main/templates/drafts').toPath())

return true
