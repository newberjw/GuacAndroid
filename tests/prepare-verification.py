from pathlib import Path
from datetime import datetime,timedelta,timezone
from cryptography import x509
from cryptography.x509.oid import NameOID,ExtendedKeyUsageOID
from cryptography.hazmat.primitives import hashes,serialization
from cryptography.hazmat.primitives.asymmetric import rsa
import ipaddress,secrets
root=Path(__file__).resolve().parents[1]
private=root/'.release-local';private.mkdir(exist_ok=True)
assert not (private/'NOT-FOR-DISTRIBUTION.p12').exists(), 'Refusing to replace an existing verification identity'
key=rsa.generate_private_key(public_exponent=65537,key_size=2048)
name=x509.Name([x509.NameAttribute(NameOID.COMMON_NAME,'GuacAndroid temporary verification')])
cert=(x509.CertificateBuilder().subject_name(name).issuer_name(name).public_key(key.public_key())
 .serial_number(x509.random_serial_number()).not_valid_before(datetime.now(timezone.utc)-timedelta(minutes=5))
 .not_valid_after(datetime.now(timezone.utc)+timedelta(days=30))
 .add_extension(x509.BasicConstraints(ca=True,path_length=0),True)
 .add_extension(x509.SubjectAlternativeName([x509.IPAddress(ipaddress.ip_address('10.0.2.2')),x509.IPAddress(ipaddress.ip_address('127.0.0.1'))]),False)
 .add_extension(x509.ExtendedKeyUsage([ExtendedKeyUsageOID.SERVER_AUTH]),False).sign(key,hashes.SHA256()))
(private/'fixture-key.pem').write_bytes(key.private_bytes(serialization.Encoding.PEM,serialization.PrivateFormat.PKCS8,serialization.NoEncryption()))
(private/'fixture-cert.pem').write_bytes(cert.public_bytes(serialization.Encoding.PEM))
p=root/'app/src/releaseCheck/res/raw/verification_ca.pem';p.parent.mkdir(parents=True,exist_ok=True);p.write_bytes(cert.public_bytes(serialization.Encoding.PEM))
(private/'verification-password.txt').write_text(secrets.token_urlsafe(32),encoding='utf-8')

import os,subprocess,cryptography
env=os.environ.copy();env['GUAC_CHECK_PASSWORD']=(private/'verification-password.txt').read_text(encoding='utf-8')
tool=Path(env['JAVA_HOME'])/'bin'/('keytool.exe' if os.name=='nt' else 'keytool')
subprocess.run([str(tool),'-genkeypair','-keystore',str(private/'NOT-FOR-DISTRIBUTION.p12'),'-storepass:env','GUAC_CHECK_PASSWORD','-keypass:env','GUAC_CHECK_PASSWORD','-alias','verification','-dname','CN=GuacAndroid Temporary Verification','-keyalg','RSA','-keysize','3072','-validity','30','-storetype','PKCS12'],env=env,check=True)
print('Temporary verification identity and TLS fixture prepared; NOT FOR DISTRIBUTION. cryptography',cryptography.__version__)
