/*
 * Copyright (C) 2026 just-fabs (Babblesmith)
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 */

package dev.patrickgold.florisboard.dictate.secrets

/**
 * The crypto building block under [SecretStore]. An interface so unit tests can use a fake: the Android
 * Keystore does not exist on the JVM.
 *
 * Both calls throw on any failure (wrong key, damaged data, missing keystore); [SecretStore] treats that as
 * "nothing stored", never as a crash.
 */
interface SecretCipher {
    fun encrypt(plain: ByteArray): ByteArray
    fun decrypt(sealed: ByteArray): ByteArray
}
