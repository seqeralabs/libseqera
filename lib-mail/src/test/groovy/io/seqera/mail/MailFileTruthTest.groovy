/*
 * Copyright 2026, Seqera Labs
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 *
 */

package io.seqera.mail

import spock.lang.Specification

import java.nio.file.NoSuchFileException
import java.nio.file.Path
import javax.mail.MessagingException

/**
 * Groovy 5 makes a {@link File} or {@link Path} true only when the file exists, unless the JVM runs
 * with {@code -Dgroovy.truth.file.exists.enabled=false}. Mail attachments and bodies given as a file
 * that does not exist must still be kept and reported, not dropped as if they were null.
 */
class MailFileTruthTest extends Specification {

    static final File MISSING_FILE = new File('/no/such/dir/report.pdf')
    static final Path MISSING_PATH = Path.of('/no/such/dir/notes.txt')

    def 'should report the file name of an attachment whose file does not exist'() {
        expect:
        new MailAttachment(MISSING_FILE).fileName == 'report.pdf'
        new MailAttachment(MISSING_PATH).fileName == 'notes.txt'
    }

    def 'should keep an attachment whose file does not exist'() {
        when:
        def mail = Mail.of(attach: attachment)

        then:
        mail.attachments.size() == 1
        mail.attachments[0].file == expected

        where:
        attachment   | expected
        MISSING_FILE | MISSING_FILE
        MISSING_PATH | MISSING_PATH.toFile()
    }

    def 'should keep an attachment added on its own whose file does not exist'() {
        given:
        def mail = new Mail()

        when:
        mail.attach(MISSING_PATH)

        then:
        mail.attachments*.file == [MISSING_PATH.toFile()]
    }

    def 'should fail on a body file that does not exist'() {
        when:
        Mail.of(body: MISSING_PATH)

        then:
        thrown(NoSuchFileException)
    }

    def 'should fail on a text file that does not exist'() {
        when:
        Mail.of(text: MISSING_FILE)

        then:
        thrown(FileNotFoundException)
    }

    def 'should report an attachment whose file does not exist when sending'() {
        given:
        def mailer = new Mailer()

        when:
        mailer.createAttachment(new MailAttachment(MISSING_FILE))

        then:
        def e = thrown(MessagingException)
        e.message == "The following attachment file does not exist: $MISSING_FILE"
    }
}
