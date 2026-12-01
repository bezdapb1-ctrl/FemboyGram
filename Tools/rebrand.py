"""Renames user-visible Nagram XF / AyuGram strings to FemboyGram.

Safe to run again after merging upstream. Code identifiers, package names and
credits stay untouched so merges keep working and the GPL notices survive.
"""
import json
import re
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
APP = ROOT / 'TMessagesProj'
NAME = 'FemboyGram'
PACKAGE = 'com.femboygram.app'
BRANDS = re.compile(r'Nagram[ _]?XF?(?![A-Za-z_])|(?<!@)AyuGram(?![A-Za-z])')
KEEP = {'NaxAboutDesc', 'XChannel', 'NagramXForkChannel', 'PluginsEmptyChannelHint'}


def edit(path, *pairs):
    path = APP / path
    text = path.read_bytes().decode('utf-8')
    for old, new in pairs:
        if new in text and (old not in text or old in new):
            continue
        if old not in text:
            raise SystemExit(f'{path}: not found: {old[:60]}')
        text = text.replace(old, new)
    path.write_bytes(text.encode('utf-8'))


def strings():
    changed = 0
    pattern = re.compile(r'(<string name="([^"]+)"[^>]*>)(.*?)(</string>)', re.S)
    for path in sorted((APP / 'src/main/res').glob('values*/strings*.xml')):
        text = path.read_bytes().decode('utf-8')

        def repl(m):
            nonlocal changed
            if m[2] in KEEP:
                return m[0]
            value = BRANDS.sub(NAME, m[3])
            changed += value != m[3]
            return m[1] + value + m[4]

        new = pattern.sub(repl, text)
        if new != text:
            path.write_bytes(new.encode('utf-8'))
    print('strings changed:', changed)


def main():
    strings()
    java = 'src/main/java/'
    edit('../gradle.properties', ('APP_PACKAGE=fork.risin42.nagramx', 'APP_PACKAGE=' + PACKAGE))
    edit(java + 'com/exteragram/messenger/utils/text/LocaleUtils.java', ('"Nagram XF"', f'"{NAME}"'))
    edit(java + 'org/telegram/messenger/AndroidUtilities.java', ('DIRECTORY_PICTURES), "Nagram")', f'DIRECTORY_PICTURES), "{NAME}")'))
    edit(java + 'org/telegram/ui/ProfileActivity.java', ('"NagramX-"', f'"{NAME}-"'))
    edit(java + 'tw/nekomimi/nekogram/filters/RegexFiltersSettingActivity.java', ('"NagramXF Filters"', f'"{NAME} Filters"'))
    edit(java + 'tw/nekomimi/nekogram/NekoConfig.java', ('"customSavePath", configTypeString, "Nagram"', f'"customSavePath", configTypeString, "{NAME}"'))
    edit(java + 'tw/nekomimi/nekogram/settings/NekoAboutActivity.java', ('"Nagram XF v"', f'"{NAME} v"'))
    edit(java + 'tw/nekomimi/nekogram/utils/AndroidUtil.java', ('"Nagram XF v"', f'"{NAME} v"'))
    edit('src/main/kotlin/xyz/nextalone/nagram/NaConfig.kt',
         ('"Nagram XF"', f'"{NAME}"'),
         ('"DisableCrashlyticsCollection",\n            ConfigItem.configTypeBool,\n            false',
          '"DisableCrashlyticsCollection",\n            ConfigItem.configTypeBool,\n            true'))
    edit('build.gradle', ("gramName = 'NagramXF'", f"gramName = '{NAME}'"))
    # Upstream updates would offer another app, and the channel prompt is theirs.
    edit(java + 'tw/nekomimi/nekogram/helpers/remote/UpdateHelper.java',
         ('        this.updateAlways = updateAlways;\n        load(delegate);', '        delegate.onTLResponse(null, null);'))
    edit(java + 'org/telegram/ui/DialogsActivity.java',
         ('        JoinOfficialChannelHelper.postCheck(getParentActivity(), currentAccount);\n', ''))
    edit('build.gradle', ("        def appId = '6'\n        def appHash = 'eb06d4abfb49dc3eeb1aeb98ae0f581e'",
                          "        def appId = System.getenv('TELEGRAM_APP_ID') ?: '0'\n        def appHash = System.getenv('TELEGRAM_APP_HASH') ?: ''"))
    # The placeholder project only satisfies the build: no crash reports, no FCM.
    (APP / 'google-services.json').write_text(json.dumps({
        'project_info': {'project_number': '1', 'project_id': 'femboygram-local', 'storage_bucket': 'femboygram-local.invalid'},
        'client': [{
            'client_info': {'mobilesdk_app_id': '1:1:android:0000000000000000000000',
                            'android_client_info': {'package_name': PACKAGE}},
            'oauth_client': [],
            'api_key': [{'current_key': 'AIza' + '0' * 35}],
            'services': {'appinvite_service': {'other_platform_oauth_client': []}},
        }],
        'configuration_version': '1',
    }, indent=2) + '\n', encoding='utf-8')


if __name__ == '__main__':
    main()
