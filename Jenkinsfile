node {
   stage('Clone') {
      checkout scm
   }
   
   stage('Build') {
       sh "${tool 'M3'}/bin/mvn clean package -U"
   }
   
   stage('Archive') {
      archiveArtifacts artifacts: 'target/*.jar', fingerprint: true
   }
}
